package com.cs246.convoy.search;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

/**
 * Strategy pattern: A*'s heuristic h(s) — an estimate (in dollars) of the cost still needed to reach
 * the goal. Must be admissible (never overestimate) for A* to return an optimal-cost plan.
 */
public interface Heuristic {
    int estimate(State s, RoadNetwork net, TruckConfig cfg);
    String name();
}
