package com.cs246.convoy.demo;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads editable demo maps from {@code demo/maps.json}, optional price defaults from
 * {@code demo/config.json}, and also registers research / {@link com.cs246.convoy.scenario.EnvironmentFactory}
 * maps so the visual demo and experiment code share one project.
 */
public final class DemoMapCatalog {

    public record StationSpec(int id, String name, boolean sells, int price, double x, double y) { }
    public record EdgeSpec(int a, int b, int km) { }

    public record DemoMap(
            String id,
            String title,
            int tankCapacity,
            int startFuel,
            int budget,
            int maxOutages,
            List<StationSpec> stations,
            List<EdgeSpec> edges
    ) {
        /** Copy with per-station price overrides keyed by station name (e.g. E=4, F=1). */
        public DemoMap withPrices(Map<String, Integer> priceByName) {
            if (priceByName == null || priceByName.isEmpty()) return this;
            List<StationSpec> next = new ArrayList<>();
            for (StationSpec st : stations) {
                Integer p = priceByName.get(st.name());
                if (p != null && st.sells()) next.add(new StationSpec(st.id(), st.name(), true, p, st.x(), st.y()));
                else next.add(st);
            }
            return new DemoMap(id, title, tankCapacity, startFuel, budget, maxOutages, next, edges);
        }

        /** Copy with truck/mission numbers overridden (null = keep current). */
        public DemoMap withTruck(Integer newCapacity, Integer newStartFuel, Integer newBudget) {
            return new DemoMap(
                    id, title,
                    newCapacity != null ? newCapacity : tankCapacity,
                    newStartFuel != null ? newStartFuel : startFuel,
                    newBudget != null ? newBudget : budget,
                    maxOutages, stations, edges);
        }

        public RoadNetwork network() {
            RoadNetwork net = new RoadNetwork();
            for (StationSpec st : stations) {
                if (st.sells()) net.addStation(Station.selling(st.id(), st.name(), st.price()));
                else net.addStation(Station.nonSelling(st.id(), st.name()));
            }
            for (EdgeSpec e : edges) net.addEdge(e.a(), e.b(), e.km());
            int startId = stations.stream()
                    .filter(st -> !st.sells())
                    .map(StationSpec::id)
                    .findFirst()
                    .orElse(stations.get(0).id());
            return net.setStart(startId);
        }

        public TruckConfig config() {
            return new TruckConfig.Builder()
                    .tankCapacity(tankCapacity)
                    .startFuel(startFuel)
                    .budget(budget)
                    .kmPerLiter(1)
                    .fuelStep(1)
                    .build();
        }

        public List<Integer> failable() {
            List<Integer> ids = new ArrayList<>();
            for (StationSpec st : stations) if (st.sells()) ids.add(st.id());
            return ids;
        }

        public Map<Integer, double[]> layout() {
            Map<Integer, double[]> m = new LinkedHashMap<>();
            for (StationSpec st : stations) m.put(st.id(), new double[]{st.x(), st.y()});
            return m;
        }
    }

    private final Map<String, DemoMap> maps = new LinkedHashMap<>();
    private final Map<String, Map<String, Integer>> fileOverrides = new LinkedHashMap<>();
    private final Map<String, TruckOverride> truckOverrides = new LinkedHashMap<>();
    private String defaultMapId = "grid";
    private double defaultP = 0.4;

    public record TruckOverride(Integer tankCapacity, Integer startFuel, Integer budget) { }

    public static DemoMapCatalog load() {
        Path root = Path.of("demo");
        DemoMapCatalog cat = new DemoMapCatalog();
        try {
            String mapsText = Files.readString(root.resolve("maps.json"), StandardCharsets.UTF_8);
            cat.parseMaps(mapsText);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load demo/maps.json (run DemoServer from project root)", e);
        }
        Path cfg = root.resolve("config.json");
        if (Files.isRegularFile(cfg)) {
            try {
                cat.parseConfig(Files.readString(cfg, StandardCharsets.UTF_8));
            } catch (Exception e) {
                System.err.println("Warning: could not read demo/config.json: " + e.getMessage());
            }
        }
        // Research + EnvironmentFactory maps live alongside JSON maps for the final-paper demo.
        cat.registerAll(DemoFactoryBridge.researchDemoMaps());
        cat.registerAll(DemoFactoryBridge.demoFactoryMaps());
        return cat;
    }

    /** Register or replace maps (used for factory / research bridges and live random generation). */
    public void register(DemoMap map) {
        maps.put(map.id(), map);
    }

    public void registerAll(List<DemoMap> list) {
        for (DemoMap m : list) register(m);
    }

    private void parseMaps(String text) {
        Map<String, Object> root = JsonLite.obj(JsonLite.parse(text));
        for (Object o : JsonLite.arr(root.get("maps"))) {
            Map<String, Object> m = JsonLite.obj(o);
            List<StationSpec> stations = new ArrayList<>();
            for (Object so : JsonLite.arr(m.get("stations"))) {
                Map<String, Object> s = JsonLite.obj(so);
                stations.add(new StationSpec(
                        JsonLite.numInt(s.get("id"), 0),
                        JsonLite.str(s.get("name"), "?"),
                        JsonLite.bool(s.get("sells"), false),
                        JsonLite.numInt(s.get("price"), 0),
                        JsonLite.numDouble(s.get("x"), 100),
                        JsonLite.numDouble(s.get("y"), 100)
                ));
            }
            List<EdgeSpec> edges = new ArrayList<>();
            for (Object eo : JsonLite.arr(m.get("edges"))) {
                Map<String, Object> e = JsonLite.obj(eo);
                edges.add(new EdgeSpec(
                        JsonLite.numInt(e.get("a"), 0),
                        JsonLite.numInt(e.get("b"), 0),
                        JsonLite.numInt(e.get("km"), 1)
                ));
            }
            DemoMap map = new DemoMap(
                    JsonLite.str(m.get("id"), "map"),
                    JsonLite.str(m.get("title"), "map"),
                    JsonLite.numInt(m.get("tankCapacity"), 30),
                    JsonLite.numInt(m.get("startFuel"), 20),
                    JsonLite.numInt(m.get("budget"), 100),
                    JsonLite.numInt(m.get("maxOutages"), 2),
                    stations,
                    edges
            );
            maps.put(map.id(), map);
        }
    }

    private void parseConfig(String text) {
        Map<String, Object> root = JsonLite.obj(JsonLite.parse(text));
        defaultMapId = JsonLite.str(root.get("defaultMapId"), defaultMapId);
        defaultP = JsonLite.numDouble(root.get("defaultP"), defaultP);
        Object ov = root.get("priceOverrides");
        if (ov != null) {
            Map<String, Object> byMap = JsonLite.obj(ov);
            for (var e : byMap.entrySet()) {
                Map<String, Integer> prices = new LinkedHashMap<>();
                if (e.getValue() != null) {
                    for (var pe : JsonLite.obj(e.getValue()).entrySet()) {
                        prices.put(pe.getKey(), JsonLite.numInt(pe.getValue(), 0));
                    }
                }
                fileOverrides.put(e.getKey(), prices);
            }
        }
        Object truck = root.get("truckOverrides");
        if (truck != null) {
            for (var e : JsonLite.obj(truck).entrySet()) {
                if (e.getValue() == null) continue;
                Map<String, Object> t = JsonLite.obj(e.getValue());
                truckOverrides.put(e.getKey(), new TruckOverride(
                        t.containsKey("tankCapacity") ? JsonLite.numInt(t.get("tankCapacity"), 0) : null,
                        t.containsKey("startFuel") ? JsonLite.numInt(t.get("startFuel"), 0) : null,
                        t.containsKey("budget") ? JsonLite.numInt(t.get("budget"), 0) : null
                ));
            }
        }
    }

    public List<DemoMap> all() { return List.copyOf(maps.values()); }

    public DemoMap require(String id) {
        DemoMap m = maps.get(id);
        if (m == null) throw new IllegalArgumentException("unknown map id: " + id);
        return m;
    }

    /** Map with file-config overrides applied (before UI overrides). */
    public DemoMap resolved(String id) {
        DemoMap base = require(id).withPrices(fileOverrides.getOrDefault(id, Map.of()));
        TruckOverride t = truckOverrides.get(id);
        if (t != null) base = base.withTruck(t.tankCapacity(), t.startFuel(), t.budget());
        return base;
    }

    public String defaultMapId() { return defaultMapId; }

    public double defaultP() { return defaultP; }

    /** scenario API id -> map id */
    public static String mapIdForScenario(String scenario) {
        return switch (scenario) {
            case "live-hub", "live" -> "hub";
            case "live-triangle" -> "triangle";
            case "live-grid" -> "grid";
            default -> scenario.startsWith("live-") ? scenario.substring(5) : "grid";
        };
    }
}
