package com.cs246.convoy.log;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

import java.util.List;
import java.util.Set;

/**
 * Observer pattern: the planner and agent emit decision events; a logger turns them into readable
 * explanations. All methods are no-ops by default, so a silent logger is just {@link #SILENT} and a
 * verbose one ({@link ConsoleLogger}) only overrides what it cares about.
 */
public interface DecisionLogger {

    /** A silent logger (used by tests). */
    DecisionLogger SILENT = new DecisionLogger() { };

    default void expand(State s, int g, int h, int f) { }

    default void evaluate(State s, Action a, int cost, int f, RoadNetwork net, TruckConfig cfg) { }

    default void planFound(List<Action> plan, int totalCost, RoadNetwork net) { }

    default void noPlan() { }

    default void execute(int step, State before, Action a, int cost, RoadNetwork net, TruckConfig cfg) { }

    /** Emitted after a movement step when the observed set of offline stations has changed. */
    default void worldChanged(Set<Integer> offline, RoadNetwork net) { }

    default void replan(State from, String reason, RoadNetwork net) { }

    default void message(String m) { }
}
