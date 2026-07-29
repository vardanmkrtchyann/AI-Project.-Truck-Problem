package com.cs246.convoy.scenario;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

import java.util.List;

/**
 * Named experimental environments used for analysis.
 *
 * <p>Each environment packages a road network, the stations that may fail, a truck config, and the
 * outage cap {@code G}. Keeping them in one place makes multi-map experiments reproducible.</p>
 */
public final class Environments {

    /** Bundle describing one experimental setting. */
    public record Env(
            String id,
            String title,
            String description,
            RoadNetwork network,
            List<Integer> failable,
            TruckConfig config,
            int maxOutages
    ) { }

    private Environments() { }

    /** All environments used in the report's comparative study. */
    public static List<Env> all() {
        return List.of(triangle(), chain(), star(), flatPrices(), distantCheap(), complexHub());
    }

    /**
     * Large ({@code n ≥ 1000}) factory-built maps with different topologies and setups.
     * See {@link EnvironmentFactory#largeSuite()}.
     */
    public static List<Env> large() {
        return EnvironmentFactory.largeSuite();
    }

    /**
     * E1 — Triangle with a redundant C–B link (the original demo map).
     * Prices: A=$3, B=$1, C=$2. Short trips; several purchase alternatives.
     */
    public static Env triangle() {
        int START = 0, A = 1, B = 2, C = 3;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(A, "A", 3))
                .addStation(Station.selling(B, "B", 1))
                .addStation(Station.selling(C, "C", 2))
                .addEdge(START, A, 5).addEdge(A, B, 5).addEdge(A, C, 5).addEdge(C, B, 5)
                .setStart(START);
        return new Env("E1-triangle", "Triangle (redundant)",
                "3 sellers; cheap B nearby; C–B link gives routing choice.",
                net, List.of(A, B, C), truck(30, 20, 100), 2);
    }

    /**
     * E2 — Linear chain. The cheapest station is farthest, so reaching it burns more fuel and
     * forces a larger purchase if you wait for the cheap price.
     * <pre>Start — A($4) — B($2) — C($1)</pre>
     */
    public static Env chain() {
        int START = 0, A = 1, B = 2, C = 3;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(A, "A", 4))
                .addStation(Station.selling(B, "B", 2))
                .addStation(Station.selling(C, "C", 1))
                .addEdge(START, A, 5).addEdge(A, B, 5).addEdge(B, C, 5)
                .setStart(START);
        return new Env("E2-chain", "Chain (cheap is far)",
                "3 sellers on a line; C is cheapest but 15 km away.",
                net, List.of(A, B, C), truck(30, 25, 120), 2);
    }

    /**
     * E3 — Star / hub. Many purchase alternatives from a central hub.
     * <pre>Start — Hub($5) — {Cheap($1), Mid($2), Pricey($3)}</pre>
     */
    public static Env star() {
        int START = 0, HUB = 1, CHEAP = 2, MID = 3, PRICEY = 4;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(HUB, "Hub", 5))
                .addStation(Station.selling(CHEAP, "Cheap", 1))
                .addStation(Station.selling(MID, "Mid", 2))
                .addStation(Station.selling(PRICEY, "Pricey", 3))
                .addEdge(START, HUB, 5)
                .addEdge(HUB, CHEAP, 5).addEdge(HUB, MID, 5).addEdge(HUB, PRICEY, 5)
                .setStart(START);
        return new Env("E3-star", "Star hub (many alternatives)",
                "4 sellers; hub fans out to three leaf prices.",
                net, List.of(HUB, CHEAP, MID, PRICEY), truck(30, 20, 120), 3);
    }

    /**
     * E4 — Same triangle topology as E1, but flat prices (all $2). Outages change availability,
     * not the unit price of the remaining pumps.
     */
    public static Env flatPrices() {
        int START = 0, A = 1, B = 2, C = 3;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(A, "A", 2))
                .addStation(Station.selling(B, "B", 2))
                .addStation(Station.selling(C, "C", 2))
                .addEdge(START, A, 5).addEdge(A, B, 5).addEdge(A, C, 5).addEdge(C, B, 5)
                .setStart(START);
        return new Env("E4-flat", "Flat prices",
                "Same graph as E1; every seller charges $2/L.",
                net, List.of(A, B, C), truck(30, 20, 100), 2);
    }

    /**
     * E5 — Cheap station is far and the near stations are expensive; start fuel is tighter.
     * Stresses fuel burn vs. price trade-off under outages.
     * <pre>Start — Near($5) — Mid($4) — FarCheap($1), plus Near—Far shortcut 12 km</pre>
     */
    public static Env distantCheap() {
        int START = 0, NEAR = 1, MID = 2, FAR = 3;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(NEAR, "Near", 5))
                .addStation(Station.selling(MID, "Mid", 4))
                .addStation(Station.selling(FAR, "FarCheap", 1))
                .addEdge(START, NEAR, 4)
                .addEdge(NEAR, MID, 5)
                .addEdge(MID, FAR, 5)
                .addEdge(NEAR, FAR, 12) // costly shortcut
                .setStart(START);
        return new Env("E5-distant", "Distant cheap + tight start fuel",
                "FarCheap=$1 is attractive but expensive to reach; startFuel=16.",
                net, List.of(NEAR, MID, FAR), truck(30, 16, 150), 2);
    }

    /**
     * E6 — Complex hub used by the visual demo. C ($1) is optimal when all online; D ($2) is next.
     * <pre>Start — Hub($5) — {C($1), D($2), B($3), E($4)} with leaf links</pre>
     */
    public static Env complexHub() {
        int START = 0, HUB = 1, C = 2, D = 3, B = 4, E = 5;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(HUB, "Hub", 5))
                .addStation(Station.selling(C, "C", 1))
                .addStation(Station.selling(D, "D", 2))
                .addStation(Station.selling(B, "B", 3))
                .addStation(Station.selling(E, "E", 4))
                .addEdge(START, HUB, 5)
                .addEdge(HUB, C, 5).addEdge(HUB, D, 5).addEdge(HUB, B, 5).addEdge(HUB, E, 6)
                .addEdge(C, D, 4).addEdge(D, B, 4).addEdge(B, E, 4)
                .setStart(START);
        return new Env("E6-complex", "Complex hub (C optimal)",
                "C=$1 is cheapest; if C blows up, next-best is usually D=$2.",
                net, List.of(HUB, C, D, B, E), truck(30, 22, 100), 3);
    }

    /**
     * E7 — City ring with 10 nodes (Start + 9 sellers). Cheap depot is across town.
     * Outages force longer detours and fallback prices.
     */
    public static Env cityRing() {
        int S = 0, N = 1, NE = 2, E = 3, SE = 4, SO = 5, SW = 6, W = 7, NW = 8, CTR = 9;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(S, "Start"))
                .addStation(Station.selling(N, "North", 3))
                .addStation(Station.selling(NE, "NE", 2))
                .addStation(Station.selling(E, "East", 1))   // cheapest
                .addStation(Station.selling(SE, "SE", 4))
                .addStation(Station.selling(SO, "South", 2))
                .addStation(Station.selling(SW, "SW", 3))
                .addStation(Station.selling(W, "West", 5))
                .addStation(Station.selling(NW, "NW", 4))
                .addStation(Station.selling(CTR, "Center", 6))
                .addEdge(S, N, 4).addEdge(S, NW, 5).addEdge(S, W, 5)
                .addEdge(N, NE, 4).addEdge(NE, E, 4).addEdge(E, SE, 4)
                .addEdge(SE, SO, 4).addEdge(SO, SW, 4).addEdge(SW, W, 4).addEdge(W, NW, 4).addEdge(NW, N, 4)
                .addEdge(CTR, N, 3).addEdge(CTR, E, 3).addEdge(CTR, SO, 3).addEdge(CTR, W, 3)
                .addEdge(CTR, NE, 4).addEdge(CTR, SE, 4)
                .setStart(S);
        return new Env("E7-city", "City ring (10 nodes)",
                "9 sellers around a center; East=$1 is cheapest if it survives.",
                net, List.of(N, NE, E, SE, SO, SW, W, NW, CTR), truck(35, 24, 150), 4);
    }

    /**
     * E8 — Grid town with 9 nodes (Start + 3×3 sellers minus one corner used as Start link).
     * Actually: Start + 8 grid sellers = 9 nodes; add MidEast for 10.
     */
    public static Env gridTown() {
        // 10 nodes: Start + 3x3 grid of sellers
        int S = 0;
        int A = 1, B = 2, C = 3;
        int D = 4, E = 5, F = 6;
        int G = 7, H = 8, I = 9;
        RoadNetwork net = new RoadNetwork()
                .addStation(Station.nonSelling(S, "Start"))
                .addStation(Station.selling(A, "A", 4))
                .addStation(Station.selling(B, "B", 3))
                .addStation(Station.selling(C, "C", 5))
                .addStation(Station.selling(D, "D", 2))
                .addStation(Station.selling(E, "E", 1)) // cheapest center
                .addStation(Station.selling(F, "F", 3))
                .addStation(Station.selling(G, "G", 4))
                .addStation(Station.selling(H, "H", 2))
                .addStation(Station.selling(I, "I", 5))
                .addEdge(S, A, 4).addEdge(S, D, 5)
                .addEdge(A, B, 4).addEdge(B, C, 4)
                .addEdge(A, D, 4).addEdge(B, E, 4).addEdge(C, F, 4)
                .addEdge(D, E, 4).addEdge(E, F, 4)
                .addEdge(D, G, 4).addEdge(E, H, 4).addEdge(F, I, 4)
                .addEdge(G, H, 4).addEdge(H, I, 4)
                .addEdge(C, I, 6) // diagonal-ish bypass
                .setStart(S);
        return new Env("E8-grid", "Grid town (10 nodes)",
                "3×3 seller grid; center E=$1 is optimal until outages force edges.",
                net, List.of(A, B, C, D, E, F, G, H, I), truck(35, 24, 160), 4);
    }

    /** Station ids on {@link #complexHub()} for scripted demos. */
    public static final class ComplexIds {
        public static final int START = 0, HUB = 1, C = 2, D = 3, B = 4, E = 5;
        private ComplexIds() { }
    }

    /** Useful ids on {@link #cityRing()}. */
    public static final class CityIds {
        public static final int EAST = 3; // cheapest
        public static final int SOUTH = 5;
        private CityIds() { }
    }

    /** Useful ids on {@link #gridTown()}. */
    public static final class GridIds {
        public static final int E = 5; // cheapest center
        public static final int D = 4;
        public static final int H = 8;
        private GridIds() { }
    }

    private static TruckConfig truck(int capacity, int startFuel, int budget) {
        return new TruckConfig.Builder()
                .tankCapacity(capacity)
                .startFuel(startFuel)
                .kmPerLiter(1)
                .fuelStep(1)
                .budget(budget)
                .build();
    }
}
