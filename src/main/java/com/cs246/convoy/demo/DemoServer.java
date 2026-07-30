package com.cs246.convoy.demo;

import com.cs246.convoy.agent.World;
import com.cs246.convoy.demo.DemoMapCatalog.DemoMap;
import com.cs246.convoy.demo.DemoMapCatalog.StationSpec;
import com.cs246.convoy.scenario.EnvironmentFactory;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * Tiny HTTP frontend for the visual demo, backed by real {@link SteppingSimulator} / A* / {@link World}.
 *
 * <p>Maps and default prices come from {@code demo/maps.json} + {@code demo/config.json}.
 * The browser can override prices per Restart.</p>
 */
public final class DemoServer {

    private static final int PORT = 8080;
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();
    private static DemoMapCatalog CATALOG;

    private record Session(String id, DemoMap map, SteppingSimulator sim) { }

    public static void main(String[] args) throws Exception {
        CATALOG = DemoMapCatalog.load();
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 0);
        server.createContext("/", DemoServer::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Demo server running at http://localhost:" + PORT + "/");
        System.out.println("Maps: demo/maps.json + EnvironmentFactory + research Environments");
        System.out.println("Price defaults: demo/config.json");
        System.out.println("Each Next click runs real A* + World.tick().");
        System.out.println("Registered maps: " + CATALOG.all().size());
    }

    private static void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
                cors(ex);
                ex.sendResponseHeaders(204, -1);
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && ("/".equals(path) || path.isEmpty())) {
                redirect(ex, "/demo/visual-demo.html");
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && path.startsWith("/demo/")) {
                serveStatic(ex, path.substring("/demo/".length()));
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && "/api/scenarios".equals(path)) {
                json(ex, 200, scenariosJson());
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && "/api/maps".equals(path)) {
                json(ex, 200, mapsJson());
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod()) && "/api/session".equals(path)) {
                json(ex, 200, createSession(readBody(ex)));
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod()) && "/api/factory/random".equals(path)) {
                json(ex, 200, createFactoryMap(readBody(ex)));
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && "/api/factory/info".equals(path)) {
                json(ex, 200, factoryInfoJson());
                return;
            }
            if ("POST".equalsIgnoreCase(ex.getRequestMethod()) && path.startsWith("/api/session/")
                    && path.endsWith("/next")) {
                String id = path.substring("/api/session/".length(), path.length() - "/next".length());
                json(ex, 200, stepSession(id));
                return;
            }
            if ("GET".equalsIgnoreCase(ex.getRequestMethod()) && path.startsWith("/api/session/")) {
                String id = path.substring("/api/session/".length());
                json(ex, 200, getSession(id));
                return;
            }
            json(ex, 404, "{\"error\":\"not found\"}");
        } catch (Exception e) {
            e.printStackTrace();
            json(ex, 500, "{\"error\":" + Json.str(String.valueOf(e.getMessage())) + "}");
        }
    }

    private static String scenariosJson() {
        return mapsAndScenariosEnvelope();
    }

    private static String mapsAndScenariosEnvelope() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"defaultMapId\":").append(Json.str(CATALOG.defaultMapId()));
        sb.append(",\"defaultP\":").append(CATALOG.defaultP());
        sb.append(",\"scenarios\":[");
        boolean first = true;
        for (DemoMap m : CATALOG.all()) {
            if (!first) sb.append(',');
            first = false;
            DemoMap r = CATALOG.resolved(m.id());
            sb.append("{\"id\":").append(Json.str("live-" + m.id()))
                    .append(",\"title\":").append(Json.str(r.title()))
                    .append(",\"mapId\":").append(Json.str(m.id()))
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String mapsJson() {
        StringBuilder sb = new StringBuilder("{\"maps\":[");
        boolean first = true;
        for (DemoMap base : CATALOG.all()) {
            DemoMap m = CATALOG.resolved(base.id());
            if (!first) sb.append(',');
            first = false;
            sb.append(mapJson(m));
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String mapJson(DemoMap m) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"id\":").append(Json.str(m.id()));
        sb.append(",\"title\":").append(Json.str(m.title()));
        sb.append(",\"tankCapacity\":").append(m.tankCapacity());
        sb.append(",\"startFuel\":").append(m.startFuel());
        sb.append(",\"budget\":").append(m.budget());
        sb.append(",\"maxOutages\":").append(m.maxOutages());
        sb.append(",\"stations\":[");
        boolean first = true;
        for (StationSpec st : m.stations()) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"id\":").append(st.id())
                    .append(",\"name\":").append(Json.str(st.name()))
                    .append(",\"sells\":").append(st.sells())
                    .append(",\"price\":").append(st.price())
                    .append(",\"x\":").append(st.x())
                    .append(",\"y\":").append(st.y())
                    .append('}');
        }
        sb.append("],\"edges\":[");
        first = true;
        for (var e : m.edges()) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"a\":").append(e.a()).append(",\"b\":").append(e.b())
                    .append(",\"km\":").append(e.km()).append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String createFactoryMap(String body) {
        Map<String, Object> req = body == null || body.isBlank()
                ? Map.of()
                : JsonLite.obj(JsonLite.parse(body));
        long seed = System.currentTimeMillis() & 0xfffffffL;
        if (req.get("seed") instanceof Number n) seed = n.longValue();
        else if (req.get("seed") != null) seed = JsonLite.numInt(req.get("seed"), (int) seed);
        int nodes = JsonLite.numInt(req.get("nodes"), 20);
        String topology = JsonLite.str(req.get("topology"), "random");

        DemoMap map = DemoFactoryBridge.randomDemoMap(seed, nodes, topology);
        CATALOG.register(map);
        return "{\"ok\":true,\"map\":" + mapJson(map)
                + ",\"scenarioId\":" + Json.str("live-" + map.id())
                + ",\"largeSuiteSize\":" + EnvironmentFactory.largeSuite().size()
                + ",\"note\":" + Json.str(
                "Visual maps are capped at " + DemoFactoryBridge.DEMO_MAX_NODES
                        + " nodes. Full n≥1000 suite stays in EnvironmentFactory.largeSuite() for experiments.")
                + "}";
    }

    private static String factoryInfoJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"demoMaxNodes\":").append(DemoFactoryBridge.DEMO_MAX_NODES);
        sb.append(",\"topologies\":[\"CHAIN\",\"STAR\",\"GRID\",\"RING\",\"RANDOM_SPARSE\",\"random\"]");
        sb.append(",\"largeSuite\":[");
        boolean first = true;
        for (var env : EnvironmentFactory.largeSuite()) {
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"id\":").append(Json.str(env.id()))
                    .append(",\"title\":").append(Json.str(env.title()))
                    .append(",\"nodes\":").append(env.network().stations().size())
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String createSession(String body) {
        Map<String, Object> req = body == null || body.isBlank()
                ? Map.of()
                : JsonLite.obj(JsonLite.parse(body));

        String scenario = JsonLite.str(req.get("scenario"), "live-" + CATALOG.defaultMapId());
        String mapId = req.get("mapId") != null
                ? JsonLite.str(req.get("mapId"), CATALOG.defaultMapId())
                : DemoMapCatalog.mapIdForScenario(scenario);
        double p = JsonLite.numDouble(req.get("p"), CATALOG.defaultP());
        long seed = req.get("seed") == null ? 7L : JsonLite.numInt(req.get("seed"), 7);
        // allow large seeds
        if (req.get("seed") instanceof Number n) seed = n.longValue();

        Map<String, Integer> uiPrices = new LinkedHashMap<>();
        if (req.get("prices") != null) {
            for (var e : JsonLite.obj(req.get("prices")).entrySet()) {
                uiPrices.put(e.getKey(), JsonLite.numInt(e.getValue(), 0));
            }
        }

        DemoMap map = CATALOG.resolved(mapId).withPrices(uiPrices);
        Integer cap = req.get("tankCapacity") == null ? null : JsonLite.numInt(req.get("tankCapacity"), map.tankCapacity());
        Integer startFuel = req.get("startFuel") == null ? null : JsonLite.numInt(req.get("startFuel"), map.startFuel());
        Integer budget = req.get("budget") == null ? null : JsonLite.numInt(req.get("budget"), map.budget());
        map = map.withTruck(cap, startFuel, budget);
        int G = req.get("G") == null ? map.maxOutages() : JsonLite.numInt(req.get("G"), map.maxOutages());
        G = Math.max(0, Math.min(G, map.failable().size()));

        World world = World.stochastic(map.failable(), p, G, seed);
        SteppingSimulator sim = new SteppingSimulator(map.network(), map.config(), world);
        String id = UUID.randomUUID().toString().substring(0, 8);
        SESSIONS.put(id, new Session(id, map, sim));
        return sessionJson(SESSIONS.get(id), true);
    }

    private static String stepSession(String id) {
        Session s = SESSIONS.get(id);
        if (s == null) return "{\"error\":\"unknown session\"}";
        s.sim().next();
        return sessionJson(s, false);
    }

    private static String getSession(String id) {
        Session s = SESSIONS.get(id);
        if (s == null) return "{\"error\":\"unknown session\"}";
        return sessionJson(s, false);
    }

    private static String sessionJson(Session s, boolean includeGraph) {
        SteppingSimulator.Frame f = s.sim().current();
        StringBuilder sb = new StringBuilder();
        sb.append("{\"sessionId\":").append(Json.str(s.id()));
        sb.append(",\"envId\":").append(Json.str(s.map().id()));
        sb.append(",\"mapId\":").append(Json.str(s.map().id()));
        sb.append(",\"frame\":").append(frameJson(f));
        if (includeGraph) sb.append(",\"graph\":").append(graphFromMap(s.map()));
        sb.append('}');
        return sb.toString();
    }

    private static String graphFromMap(DemoMap m) {
        StringBuilder stations = new StringBuilder("[");
        boolean first = true;
        for (StationSpec st : m.stations()) {
            if (!first) stations.append(',');
            first = false;
            stations.append("{\"id\":").append(st.id())
                    .append(",\"name\":").append(Json.str(st.name()))
                    .append(",\"sells\":").append(st.sells())
                    .append(",\"price\":").append(st.price())
                    .append(",\"x\":").append(st.x())
                    .append(",\"y\":").append(st.y())
                    .append('}');
        }
        stations.append(']');
        StringBuilder edges = new StringBuilder("[");
        first = true;
        for (var e : m.edges()) {
            if (!first) edges.append(',');
            first = false;
            edges.append("{\"a\":").append(e.a()).append(",\"b\":").append(e.b())
                    .append(",\"km\":").append(e.km()).append('}');
        }
        edges.append(']');
        return "{\"stations\":" + stations + ",\"edges\":" + edges + "}";
    }

    private static String frameJson(SteppingSimulator.Frame f) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        sb.append("\"phase\":").append(Json.str(f.phase())).append(',');
        sb.append("\"text\":").append(Json.str(f.text())).append(',');
        sb.append("\"tone\":").append(Json.str(f.tone() == null ? "" : f.tone())).append(',');
        sb.append("\"locId\":").append(f.locId()).append(',');
        sb.append("\"locName\":").append(Json.str(f.locName())).append(',');
        sb.append("\"fuel\":").append(f.fuel()).append(',');
        sb.append("\"capacity\":").append(f.capacity()).append(',');
        sb.append("\"spent\":").append(f.spent()).append(',');
        sb.append("\"budget\":").append(f.budget()).append(',');
        sb.append("\"replans\":").append(f.replans()).append(',');
        sb.append("\"offline\":").append(Json.ints(f.offline())).append(',');
        sb.append("\"targetId\":").append(f.targetId() == null ? "null" : f.targetId()).append(',');
        sb.append("\"nextHopId\":").append(f.nextHopId() == null ? "null" : f.nextHopId()).append(',');
        sb.append("\"planLines\":").append(Json.strings(f.planLines())).append(',');
        sb.append("\"rollLines\":").append(Json.strings(f.rollLines())).append(',');
        sb.append("\"finished\":").append(f.finished()).append(',');
        sb.append("\"success\":").append(f.success());
        sb.append('}');
        return sb.toString();
    }

    private static void serveStatic(HttpExchange ex, String rel) throws IOException {
        if (rel.contains("..")) {
            json(ex, 400, "{\"error\":\"bad path\"}");
            return;
        }
        Path file = Path.of("demo", rel).toAbsolutePath().normalize();
        if (!Files.isRegularFile(file)) {
            json(ex, 404, "{\"error\":\"file not found: " + rel + "\"}");
            return;
        }
        byte[] data = Files.readAllBytes(file);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", contentType(rel));
        cors(ex);
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private static String contentType(String name) {
        if (name.endsWith(".html")) return "text/html; charset=utf-8";
        if (name.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (name.endsWith(".css")) return "text/css; charset=utf-8";
        if (name.endsWith(".json")) return "application/json; charset=utf-8";
        return "application/octet-stream";
    }

    private static void redirect(HttpExchange ex, String to) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Location", to);
        cors(ex);
        ex.sendResponseHeaders(302, -1);
    }

    private static void json(HttpExchange ex, int code, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        cors(ex);
        ex.sendResponseHeaders(code, data.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(data); }
    }

    private static void cors(HttpExchange ex) {
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static String readBody(HttpExchange ex) throws IOException {
        try (InputStream in = ex.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static final class Json {
        static String str(String s) {
            if (s == null) return "null";
            return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"")
                    .replace("\n", "\\n").replace("\r", "") + "\"";
        }
        static String strings(List<String> xs) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < xs.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(str(xs.get(i)));
            }
            return sb.append(']').toString();
        }
        static String ints(List<Integer> xs) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < xs.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(xs.get(i));
            }
            return sb.append(']').toString();
        }
    }
}
