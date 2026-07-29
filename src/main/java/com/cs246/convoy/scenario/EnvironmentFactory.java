package com.cs246.convoy.scenario;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Environments.Env;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Builds random or structured experimental environments for stress / scalability testing.
 *
 * <p>Use {@link #random(long)} / {@link #create(Spec)} for arbitrary maps, or
 * {@link #largeSuite()} for a fixed collection of {@code n ≥ 1000} node setups with different
 * topologies (chain, star, grid, ring, sparse random).</p>
 */
public final class EnvironmentFactory {

    /** Supported graph shapes. */
    public enum Topology {
        /** Linear path: Start–1–2–…–(n-1). */
        CHAIN,
        /** Start linked to a hub that fans out to every other station. */
        STAR,
        /** Approximately square lattice with 4-neighbour connectivity. */
        GRID,
        /** Cycle through all stations, plus a few random chords. */
        RING,
        /** Random spanning tree plus extra random edges (sparse connected graph). */
        RANDOM_SPARSE
    }

    /**
     * Generation parameters. {@code nodes} counts every station including Start (must be ≥ 2).
     */
    public record Spec(
            String id,
            String title,
            String description,
            Topology topology,
            int nodes,
            int minPrice,
            int maxPrice,
            int minEdgeKm,
            int maxEdgeKm,
            double sellerFraction,
            int tankCapacity,
            int startFuel,
            int budget,
            int maxOutages,
            long seed
    ) {
        public Spec {
            if (nodes < 2) throw new IllegalArgumentException("nodes must be ≥ 2");
            if (minPrice < 1 || maxPrice < minPrice) {
                throw new IllegalArgumentException("invalid price range");
            }
            if (minEdgeKm < 1 || maxEdgeKm < minEdgeKm) {
                throw new IllegalArgumentException("invalid edge-km range");
            }
            if (sellerFraction <= 0 || sellerFraction > 1) {
                throw new IllegalArgumentException("sellerFraction must be in (0, 1]");
            }
            if (tankCapacity < 1 || startFuel < 0 || startFuel > tankCapacity || budget < 0) {
                throw new IllegalArgumentException("invalid truck parameters");
            }
            if (maxOutages < 0) throw new IllegalArgumentException("maxOutages must be ≥ 0");
        }

        /** Sensible defaults for large-scale tests; override with the withers below. */
        public static Spec largeDefaults(Topology topology, int nodes, long seed) {
            return new Spec(
                    "L-" + topology.name().toLowerCase() + "-" + nodes,
                    topology.name() + " n=" + nodes,
                    "Factory-built " + topology.name().toLowerCase() + " map with " + nodes + " nodes.",
                    topology,
                    nodes,
                    1, 5,
                    1, 4,
                    0.85,
                    40,
                    25,
                    5_000,
                    5,
                    seed
            );
        }

        public Spec withId(String id) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withTitle(String title) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withDescription(String description) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withPrices(int min, int max) {
            return new Spec(id, title, description, topology, nodes, min, max,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withSellerFraction(double sellerFraction) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withTruck(int tankCapacity, int startFuel, int budget) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }

        public Spec withMaxOutages(int maxOutages) {
            return new Spec(id, title, description, topology, nodes, minPrice, maxPrice,
                    minEdgeKm, maxEdgeKm, sellerFraction, tankCapacity, startFuel, budget,
                    maxOutages, seed);
        }
    }

    private EnvironmentFactory() { }

    /**
     * Fully random environment: random topology, size in {@code [minNodes, maxNodes]}, and
     * randomized prices / truck parameters (all derived from {@code seed}).
     */
    public static Env random(long seed) {
        return random(seed, 50, 200);
    }

    /** Random environment whose node count lies in {@code [minNodes, maxNodes]} inclusive. */
    public static Env random(long seed, int minNodes, int maxNodes) {
        if (minNodes < 2 || maxNodes < minNodes) {
            throw new IllegalArgumentException("invalid node range");
        }
        Random rng = new Random(seed);
        Topology[] topologies = Topology.values();
        Topology topology = topologies[rng.nextInt(topologies.length)];
        int nodes = minNodes + rng.nextInt(maxNodes - minNodes + 1);
        int minPrice = 1 + rng.nextInt(3);
        int maxPrice = minPrice + 1 + rng.nextInt(5);
        int tank = 20 + rng.nextInt(41);          // 20..60
        int startFuel = Math.max(tank / 4, Math.min(tank - 1, 8 + rng.nextInt(tank)));
        int budget = 200 + rng.nextInt(5_000);
        int maxOutages = 1 + rng.nextInt(Math.min(8, Math.max(1, nodes / 10)));

        Spec spec = new Spec(
                "R-" + topology.name().toLowerCase() + "-" + nodes + "-s" + seed,
                "Random " + topology.name().toLowerCase() + " (n=" + nodes + ")",
                "Seeded random " + topology.name().toLowerCase() + " environment.",
                topology, nodes, minPrice, maxPrice, 1, 1 + rng.nextInt(5),
                0.5 + rng.nextDouble() * 0.5,
                tank, startFuel, budget, maxOutages, seed
        );
        return create(spec);
    }

    /** Build one environment from an explicit {@link Spec}. */
    public static Env create(Spec spec) {
        Random rng = new Random(spec.seed());
        RoadNetwork net = new RoadNetwork();

        // Station 0 is always a non-selling Start; station 1 always sells so every topology
        // (all of which attach 0–1) has an early fuel stop. Remaining nodes may sell.
        net.addStation(Station.nonSelling(0, "Start"));
        List<Integer> sellers = new ArrayList<>();
        // Mid-range gateway price so farther cheap stations still matter for planning.
        int price1 = Math.max(spec.minPrice(),
                Math.min(spec.maxPrice(), (spec.minPrice() + spec.maxPrice() + 1) / 2));
        net.addStation(Station.selling(1, "S1", price1));
        sellers.add(1);

        for (int id = 2; id < spec.nodes(); id++) {
            boolean sells = rng.nextDouble() < spec.sellerFraction();
            if (sells) {
                int price = spec.minPrice()
                        + rng.nextInt(spec.maxPrice() - spec.minPrice() + 1);
                net.addStation(Station.selling(id, "S" + id, price));
                sellers.add(id);
            } else {
                net.addStation(Station.nonSelling(id, "N" + id));
            }
        }

        switch (spec.topology()) {
            case CHAIN -> wireChain(net, spec, rng);
            case STAR -> wireStar(net, spec, rng);
            case GRID -> wireGrid(net, spec, rng);
            case RING -> wireRing(net, spec, rng);
            case RANDOM_SPARSE -> wireRandomSparse(net, spec, rng);
        }
        net.setStart(0);

        // Prefer selling stations as outage candidates; fall back to all non-start nodes.
        List<Integer> failable = sellers.isEmpty()
                ? range(1, spec.nodes())
                : List.copyOf(sellers);
        int g = Math.min(spec.maxOutages(), failable.size());

        TruckConfig config = new TruckConfig.Builder()
                .tankCapacity(spec.tankCapacity())
                .startFuel(spec.startFuel())
                .kmPerLiter(1)
                .fuelStep(1)
                .budget(spec.budget())
                .build();

        return new Env(spec.id(), spec.title(), spec.description(), net, failable, config, g);
    }

    /**
     * Fixed suite of large maps ({@code n ≥ 1000}) with deliberately different setups —
     * topology, price spread, seller density, outage cap, and truck tightness.
     */
    public static List<Env> largeSuite() {
        final int n = 1000;
        return List.of(
                create(Spec.largeDefaults(Topology.CHAIN, n, 1001L)
                        .withId("L1-chain-1000")
                        .withTitle("Large chain (cheap far)")
                        .withDescription("1000-node line; sparse sellers; cheap pumps toward the end.")
                        .withPrices(1, 6)
                        .withSellerFraction(0.35)
                        .withTruck(40, 30, 8_000)
                        .withMaxOutages(4)),

                create(Spec.largeDefaults(Topology.STAR, n, 1002L)
                        .withId("L2-star-1000")
                        .withTitle("Large star hub")
                        .withDescription("1000-node hub-and-spoke; many leaf alternatives from one hub.")
                        .withPrices(1, 4)
                        .withSellerFraction(0.95)
                        .withTruck(35, 20, 4_000)
                        .withMaxOutages(8)),

                create(Spec.largeDefaults(Topology.GRID, 1024, 1003L)
                        .withId("L3-grid-1024")
                        .withTitle("Large grid 32×32")
                        .withDescription("1024-node lattice; local detours when stations fail.")
                        .withPrices(1, 5)
                        .withSellerFraction(0.7)
                        .withTruck(45, 28, 6_000)
                        .withMaxOutages(6)),

                create(Spec.largeDefaults(Topology.RING, n, 1004L)
                        .withId("L4-ring-1000")
                        .withTitle("Large ring with chords")
                        .withDescription("1000-node cycle plus random chords; two-way long routes.")
                        .withPrices(2, 5)
                        .withSellerFraction(0.6)
                        .withTruck(40, 25, 5_000)
                        .withMaxOutages(5)),

                create(Spec.largeDefaults(Topology.RANDOM_SPARSE, 1200, 1005L)
                        .withId("L5-sparse-1200")
                        .withTitle("Large random sparse")
                        .withDescription("1200-node sparse connected graph (tree + extra edges).")
                        .withPrices(1, 7)
                        .withSellerFraction(0.5)
                        .withTruck(50, 32, 10_000)
                        .withMaxOutages(7)),

                // Extra random large maps (still n ≥ 1000) for variety across seeds.
                relabel(random(2001L, 1000, 1100),
                        "L6-random-a",
                        "Random large A",
                        "Seeded random topology with n∈[1000,1100]."),
                relabel(random(2002L, 1000, 1500),
                        "L7-random-b",
                        "Random large B",
                        "Seeded random topology with n∈[1000,1500].")
        );
    }

    /** All named small report environments plus the large factory suite. */
    public static List<Env> allIncludingLarge() {
        List<Env> all = new ArrayList<>(Environments.all());
        all.addAll(largeSuite());
        return List.copyOf(all);
    }

    // ---------------------------------------------------------------------------------------------
    // Topology wiring
    // ---------------------------------------------------------------------------------------------

    private static void wireChain(RoadNetwork net, Spec spec, Random rng) {
        for (int i = 0; i < spec.nodes() - 1; i++) {
            net.addEdge(i, i + 1, edgeKm(spec, rng));
        }
    }

    private static void wireStar(RoadNetwork net, Spec spec, Random rng) {
        int hub = 1;
        net.addEdge(0, hub, edgeKm(spec, rng));
        for (int i = 2; i < spec.nodes(); i++) {
            net.addEdge(hub, i, edgeKm(spec, rng));
        }
    }

    private static void wireGrid(RoadNetwork net, Spec spec, Random rng) {
        int n = spec.nodes();
        int cols = (int) Math.ceil(Math.sqrt(n));
        int rows = (int) Math.ceil(n / (double) cols);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int id = r * cols + c;
                if (id >= n) continue;
                if (c + 1 < cols) {
                    int right = id + 1;
                    if (right < n) net.addEdge(id, right, edgeKm(spec, rng));
                }
                if (r + 1 < rows) {
                    int down = id + cols;
                    if (down < n) net.addEdge(id, down, edgeKm(spec, rng));
                }
            }
        }
    }

    private static void wireRing(RoadNetwork net, Spec spec, Random rng) {
        int n = spec.nodes();
        for (int i = 0; i < n; i++) {
            net.addEdge(i, (i + 1) % n, edgeKm(spec, rng));
        }
        int chords = Math.max(2, n / 50);
        Set<Long> seen = new HashSet<>();
        for (int k = 0; k < chords; k++) {
            int a = rng.nextInt(n);
            int b = rng.nextInt(n);
            if (a == b) continue;
            long key = (((long) Math.min(a, b)) << 32) | Math.max(a, b);
            if (!seen.add(key)) continue;
            if (net.neighbours(a).containsKey(b)) continue;
            net.addEdge(a, b, edgeKm(spec, rng));
        }
    }

    private static void wireRandomSparse(RoadNetwork net, Spec spec, Random rng) {
        int n = spec.nodes();
        // Attach each new node to a random already-attached node (random recursive tree).
        List<Integer> attached = new ArrayList<>(n);
        attached.add(0);
        for (int node = 1; node < n; node++) {
            int parent = attached.get(rng.nextInt(attached.size()));
            net.addEdge(parent, node, edgeKm(spec, rng));
            attached.add(node);
        }
        // Extra edges for alternate routes (~ n/10).
        int extras = Math.max(1, n / 10);
        for (int k = 0; k < extras; k++) {
            int a = rng.nextInt(n);
            int b = rng.nextInt(n);
            if (a == b) continue;
            if (net.neighbours(a).containsKey(b)) continue;
            net.addEdge(a, b, edgeKm(spec, rng));
        }
    }

    private static int edgeKm(Spec spec, Random rng) {
        return spec.minEdgeKm()
                + rng.nextInt(spec.maxEdgeKm() - spec.minEdgeKm() + 1);
    }

    private static List<Integer> range(int fromInclusive, int toExclusive) {
        List<Integer> ids = new ArrayList<>(toExclusive - fromInclusive);
        for (int i = fromInclusive; i < toExclusive; i++) ids.add(i);
        return ids;
    }

    private static Env relabel(Env env, String id, String title, String description) {
        return new Env(id, title, description, env.network(), env.failable(),
                env.config(), env.maxOutages());
    }
}
