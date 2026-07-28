package com.cs246.convoy.action;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

public interface Action {

    boolean isValid(State s, RoadNetwork net, TruckConfig cfg);

    /** Dollar cost (0 for driving and transferring). */
    int cost(State s, RoadNetwork net);

    /** The resulting state (call only when {@link #isValid} is true). */
    State apply(State s, RoadNetwork net, TruckConfig cfg);

    /** Short label, e.g. {@code "driveTo(B)"}. */
    String describe(RoadNetwork net);

    /** One sentence explaining what/why, for the decision log. */
    String explain(State s, RoadNetwork net, TruckConfig cfg);
}
