package com.cs246.convoy.model;

import java.util.Set;
import java.util.TreeSet;

/**
 * Immutable snapshot the search reasons over: {@code (location, fuel, budgetLeft, closedStations)}.
 *
 * <p>There is a single fuel tank: the engine draws directly from it, and filling it is the mission
 * goal. As a {@code record} the state gets correct value-based {@code equals}/{@code hashCode} for
 * free, which is what lets A* recognise repeated states. The {@code drive}/{@code buy} methods are
 * the state transitions the actions delegate to.</p>
 */
public record State(int location, int fuel, int budgetLeft, Set<Integer> closed) {

    public State {
        closed = Set.copyOf(closed); // keep the record truly immutable
    }

    /** Success = the tank is filled to capacity without overspending. Location does not matter. */
    public boolean isGoal(TruckConfig cfg) {
        return fuel >= cfg.tankCapacity() && budgetLeft >= 0;
    }

    public boolean isClosed(int stationId) {
        return closed.contains(stationId);
    }

    public State drive(int to, int fuelBurned) {
        return new State(to, fuel - fuelBurned, budgetLeft, closed);
    }

    public State buy(int liters, int cost) {
        return new State(location, fuel + liters, budgetLeft - cost, closed);
    }

    public State withClosed(Set<Integer> newClosed) {
        return new State(location, fuel, budgetLeft, newClosed);
    }

    @Override
    public String toString() {
        String c = closed.isEmpty() ? "" : ", closed=" + new TreeSet<>(closed);
        return "State{loc=" + location + ", fuel=" + fuel + "L, budget=$" + budgetLeft + c + "}";
    }
}
