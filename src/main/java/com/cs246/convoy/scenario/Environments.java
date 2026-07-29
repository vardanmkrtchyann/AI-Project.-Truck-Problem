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
        return List.of(triangle(), chain(), star(), flatPrices(), distantCheap());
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
