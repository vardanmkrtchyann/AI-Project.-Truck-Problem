package com.cs246.convoy.demo;

import com.cs246.convoy.demo.DemoMapCatalog.DemoMap;
import com.cs246.convoy.demo.DemoMapCatalog.EdgeSpec;
import com.cs246.convoy.demo.DemoMapCatalog.StationSpec;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.scenario.EnvironmentFactory;
import com.cs246.convoy.scenario.EnvironmentFactory.Spec;
import com.cs246.convoy.scenario.EnvironmentFactory.Topology;
import com.cs246.convoy.scenario.Environments;
import com.cs246.convoy.scenario.Environments.Env;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bridges {@link EnvironmentFactory} / {@link Environments} into {@link DemoMap}s the visual UI
 * can render. Demo-scale factory topologies are sized for the SVG canvas; the full n≥1000 research
 * suite stays available via {@link EnvironmentFactory#largeSuite()} for experiments/tests.
 */
public final class DemoFactoryBridge {

    /** Soft cap so the browser SVG stays readable during presentations. */
    public static final int DEMO_MAX_NODES = 48;

    private DemoFactoryBridge() { }

    /**
     * Curated factory maps for the visual demo dropdown: one of each topology at presentation size,
     * plus a couple of seeded random maps.
     */
    public static List<DemoMap> demoFactoryMaps() {
        List<DemoMap> maps = new ArrayList<>();
        maps.add(fromEnv(EnvironmentFactory.create(
                Spec.largeDefaults(Topology.CHAIN, 18, 501L)
                        .withId("factory-chain")
                        .withTitle("Factory · Chain (18)")
                        .withDescription("Linear factory map for the visual demo.")
                        .withPrices(1, 5)
                        .withSellerFraction(0.7)
                        .withTruck(35, 24, 400)
                        .withMaxOutages(3)), Topology.CHAIN));

        maps.add(fromEnv(EnvironmentFactory.create(
                Spec.largeDefaults(Topology.STAR, 16, 502L)
                        .withId("factory-star")
                        .withTitle("Factory · Star hub (16)")
                        .withDescription("Hub-and-spoke factory map.")
                        .withPrices(1, 4)
                        .withSellerFraction(0.95)
                        .withTruck(30, 20, 300)
                        .withMaxOutages(4)), Topology.STAR));

        maps.add(fromEnv(EnvironmentFactory.create(
                Spec.largeDefaults(Topology.GRID, 25, 503L)
                        .withId("factory-grid")
                        .withTitle("Factory · Grid 5×5 (25)")
                        .withDescription("Lattice factory map.")
                        .withPrices(1, 5)
                        .withSellerFraction(0.8)
                        .withTruck(40, 26, 500)
                        .withMaxOutages(4)), Topology.GRID));

        maps.add(fromEnv(EnvironmentFactory.create(
                Spec.largeDefaults(Topology.RING, 20, 504L)
                        .withId("factory-ring")
                        .withTitle("Factory · Ring (20)")
                        .withDescription("Cycle + chords factory map.")
                        .withPrices(1, 5)
                        .withSellerFraction(0.75)
                        .withTruck(35, 24, 400)
                        .withMaxOutages(3)), Topology.RING));

        maps.add(fromEnv(EnvironmentFactory.create(
                Spec.largeDefaults(Topology.RANDOM_SPARSE, 22, 505L)
                        .withId("factory-sparse")
                        .withTitle("Factory · Sparse random (22)")
                        .withDescription("Sparse connected factory map.")
                        .withPrices(1, 6)
                        .withSellerFraction(0.65)
                        .withTruck(40, 28, 600)
                        .withMaxOutages(4)), Topology.RANDOM_SPARSE));

        Env randomEnv = EnvironmentFactory.random(606L, 20, 28);
        maps.add(relabel(fromEnv(randomEnv, guessTopology(randomEnv.id())),
                "factory-random", "Factory · Random seed 606"));

        return List.copyOf(maps);
    }

    /** Named research environments that already have fixed SVG layouts. */
    public static List<DemoMap> researchDemoMaps() {
        List<DemoMap> maps = new ArrayList<>();
        for (Env env : List.of(
                Environments.triangle(),
                Environments.chain(),
                Environments.star(),
                Environments.complexHub(),
                Environments.cityRing(),
                Environments.gridTown())) {
            Map<Integer, double[]> layout = DemoLayouts.forEnv(env.id());
            if (layout.isEmpty()) layout = layoutFor(env.network(), guessTopology(env.id()));
            maps.add(fromEnv(env, layout));
        }
        return List.copyOf(maps);
    }

    /**
     * Build a fresh random factory map for the UI (clamped to {@link #DEMO_MAX_NODES}).
     * Used by {@code POST /api/factory/random}.
     */
    public static DemoMap randomDemoMap(long seed, int nodes, String topologyName) {
        int n = Math.max(4, Math.min(DEMO_MAX_NODES, nodes));
        Topology topology = parseTopology(topologyName);
        Env env;
        if (topology == null) {
            env = EnvironmentFactory.random(seed, n, n);
            topology = guessTopology(env.id());
        } else {
            env = EnvironmentFactory.create(
                    Spec.largeDefaults(topology, n, seed)
                            .withId("factory-live-" + topology.name().toLowerCase() + "-" + seed)
                            .withTitle("Factory · " + topology.name() + " (n=" + n + ", seed=" + seed + ")")
                            .withDescription("Live-generated factory map for the visual demo.")
                            .withSellerFraction(0.75)
                            .withTruck(40, 26, 800)
                            .withMaxOutages(Math.min(5, Math.max(1, n / 5))));
        }
        return fromEnv(env, topology);
    }

    public static DemoMap fromEnv(Env env, Topology topology) {
        return fromEnv(env, layoutFor(env.network(), topology));
    }

    public static DemoMap fromEnv(Env env, Map<Integer, double[]> layout) {
        RoadNetwork net = env.network();
        List<StationSpec> stations = new ArrayList<>();
        for (Station s : net.stations()) {
            double[] xy = layout.getOrDefault(s.id(), new double[]{100, 100});
            stations.add(new StationSpec(
                    s.id(), s.name(), s.sellsFuel(), s.pricePerLiter(), xy[0], xy[1]));
        }
        // Stable order by id so the UI price grid is predictable.
        stations.sort((a, b) -> Integer.compare(a.id(), b.id()));

        List<EdgeSpec> edges = new ArrayList<>();
        for (Station s : net.stations()) {
            Map<Integer, Integer> nbrs = net.neighbours(s.id());
            if (nbrs == null) continue;
            for (var e : nbrs.entrySet()) {
                if (s.id() < e.getKey()) {
                    edges.add(new EdgeSpec(s.id(), e.getKey(), e.getValue()));
                }
            }
        }

        return new DemoMap(
                env.id(),
                env.title(),
                env.config().tankCapacity(),
                env.config().startFuel(),
                env.config().budget(),
                env.maxOutages(),
                stations,
                edges
        );
    }

    public static Map<Integer, double[]> layoutFor(RoadNetwork net, Topology topology) {
        int n = net.stations().size();
        return switch (topology == null ? Topology.RANDOM_SPARSE : topology) {
            case CHAIN -> chainLayout(n);
            case STAR -> starLayout(n);
            case GRID -> gridLayout(n);
            case RING -> ringLayout(n);
            case RANDOM_SPARSE -> sparseLayout(net);
        };
    }

    private static Map<Integer, double[]> chainLayout(int n) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        double left = 50, right = 670, top = 80, bottom = 400;
        int cols = Math.max(1, (int) Math.ceil(Math.sqrt(n * 1.6)));
        for (int id = 0; id < n; id++) {
            int row = id / cols;
            int col = id % cols;
            boolean reverse = row % 2 == 1;
            int c = reverse ? (cols - 1 - col) : col;
            double x = left + (cols == 1 ? 0 : c * (right - left) / (cols - 1));
            double y = top + (row == 0 && n <= cols ? 0
                    : row * Math.max(60, (bottom - top) / Math.max(1, (n - 1) / cols)));
            m.put(id, new double[]{x, y});
        }
        return m;
    }

    private static Map<Integer, double[]> starLayout(int n) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        m.put(0, new double[]{80, 240});   // Start
        m.put(1, new double[]{300, 240});  // Hub
        int leaves = Math.max(0, n - 2);
        for (int i = 0; i < leaves; i++) {
            double angle = -Math.PI / 2 + (2 * Math.PI * i) / Math.max(1, leaves);
            m.put(i + 2, new double[]{
                    300 + 220 * Math.cos(angle),
                    240 + 170 * Math.sin(angle)
            });
        }
        return m;
    }

    private static Map<Integer, double[]> gridLayout(int n) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        int cols = (int) Math.ceil(Math.sqrt(n));
        int rows = (int) Math.ceil(n / (double) cols);
        double left = 60, right = 660, top = 60, bottom = 420;
        for (int id = 0; id < n; id++) {
            int r = id / cols, c = id % cols;
            double x = left + (cols == 1 ? 0 : c * (right - left) / (cols - 1));
            double y = top + (rows == 1 ? 0 : r * (bottom - top) / (rows - 1));
            m.put(id, new double[]{x, y});
        }
        return m;
    }

    private static Map<Integer, double[]> ringLayout(int n) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        double cx = 360, cy = 240, rx = 280, ry = 170;
        for (int id = 0; id < n; id++) {
            double angle = -Math.PI / 2 + (2 * Math.PI * id) / n;
            m.put(id, new double[]{cx + rx * Math.cos(angle), cy + ry * Math.sin(angle)});
        }
        return m;
    }

    /** Place nodes by BFS depth from Start, fanned on arcs. */
    private static Map<Integer, double[]> sparseLayout(RoadNetwork net) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        int start = net.startId() >= 0 ? net.startId() : 0;
        Map<Integer, Integer> depth = new LinkedHashMap<>();
        Map<Integer, List<Integer>> byDepth = new LinkedHashMap<>();
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        q.add(start);
        depth.put(start, 0);
        byDepth.computeIfAbsent(0, k -> new ArrayList<>()).add(start);
        while (!q.isEmpty()) {
            int u = q.removeFirst();
            Map<Integer, Integer> nbrs = net.neighbours(u);
            if (nbrs == null) continue;
            for (int v : nbrs.keySet()) {
                if (depth.containsKey(v)) continue;
                int d = depth.get(u) + 1;
                depth.put(v, d);
                byDepth.computeIfAbsent(d, k -> new ArrayList<>()).add(v);
                q.add(v);
            }
        }
        // Any disconnected leftovers (shouldn't happen) sit on an outer arc.
        for (Station s : net.stations()) {
            if (!depth.containsKey(s.id())) {
                depth.put(s.id(), byDepth.size());
                byDepth.computeIfAbsent(byDepth.size(), k -> new ArrayList<>()).add(s.id());
            }
        }

        double cx = 360, cy = 240;
        for (var e : byDepth.entrySet()) {
            int d = e.getKey();
            List<Integer> nodes = e.getValue();
            double radius = d == 0 ? 0 : 70 + d * 55;
            for (int i = 0; i < nodes.size(); i++) {
                double angle = nodes.size() == 1 ? 0
                        : -Math.PI / 2 + (2 * Math.PI * i) / nodes.size();
                m.put(nodes.get(i), new double[]{
                        cx + radius * Math.cos(angle),
                        cy + radius * 0.75 * Math.sin(angle)
                });
            }
        }
        return m;
    }

    private static DemoMap relabel(DemoMap map, String id, String title) {
        return new DemoMap(id, title, map.tankCapacity(), map.startFuel(), map.budget(),
                map.maxOutages(), map.stations(), map.edges());
    }

    private static Topology parseTopology(String name) {
        if (name == null || name.isBlank() || "random".equalsIgnoreCase(name)) return null;
        try {
            return Topology.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Topology guessTopology(String id) {
        String s = id == null ? "" : id.toLowerCase();
        if (s.contains("chain")) return Topology.CHAIN;
        if (s.contains("star") || s.contains("hub") || s.contains("complex")) return Topology.STAR;
        if (s.contains("grid")) return Topology.GRID;
        if (s.contains("ring") || s.contains("city")) return Topology.RING;
        if (s.contains("triangle")) return Topology.RING;
        return Topology.RANDOM_SPARSE;
    }
}
