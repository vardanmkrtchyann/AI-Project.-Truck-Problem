package com.cs246.convoy.scenario;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

/**
 * Factory for the demo problem instance.
 *
 * <pre>
 *            5km        5km
 *   Start --------- A --------- B ($1/L, cheapest)
 *                   |
 *                   | 5km
 *                   C ($2/L)
 * </pre>
 *
 * Start sells no fuel. A = $3/L, B = $1/L, C = $2/L. Fill the one 30 L tank as cheaply as possible.
 * The engine draws straight from that tank, so driving burns the same fuel we are trying to stock.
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
                .setStart(START);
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
