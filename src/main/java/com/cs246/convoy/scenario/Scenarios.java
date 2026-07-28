package com.cs246.convoy.scenario;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

import java.util.List;

/**
 * Factory for the demo problem instance.
 *
 * <pre>
 *                 5km          5km
 *   Start --------------- A ($3) --------------- B ($1, cheapest)
 *                          \                     /
 *                       5km \                   / 5km
 *                            \                 /
 *                             ----- C ($2) ----
 * </pre>
 *
 * Start sells no fuel; A is the only way off the start node. From A the truck can reach the cheap
 * station B directly, or the mid-priced station C. B and C are also linked, giving the truck a way to
 * reroute when a station goes offline mid-mission. Fill the one 30&nbsp;L tank as cheaply as possible;
 * the engine draws straight from that tank, so driving burns the very fuel we are trying to stock.
 */
public final class Scenarios {

    public static final int START = 0;
    public static final int A = 1;
    public static final int B = 2;
    public static final int C = 3;

    private Scenarios() { }

    public static RoadNetwork network() {
        return new RoadNetwork()
                .addStation(Station.nonSelling(START, "Start"))
                .addStation(Station.selling(A, "A", 3))
                .addStation(Station.selling(B, "B", 1))
                .addStation(Station.selling(C, "C", 2))
                .addEdge(START, A, 5)
                .addEdge(A, B, 5)
                .addEdge(A, C, 5)
                .addEdge(C, B, 5)
                .setStart(START);
    }

    /** The stations that can go offline during a mission (Start has no depot, so it never fails). */
    public static List<Integer> failableStations() {
        return List.of(A, B, C);
    }

    public static TruckConfig config(int budget) {
        return new TruckConfig.Builder()
                .tankCapacity(30)   // filling this is the goal
                .startFuel(20)      // enough to drive a bit, but the tank must still be topped up
                .kmPerLiter(1)
                .fuelStep(1)
                .budget(budget)
                .build();
    }
}
