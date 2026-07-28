package com.cs246.convoy.action;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

/**
 * Drive to a neighbour, burning fuel. Free in dollars. Offline stations are still reachable as
 * waypoints — only buying is blocked there ({@link BuyFuelAction}).
 */
public final class DriveAction implements Action {

    private final int to;

    public DriveAction(int to) { this.to = to; }

    public int to() { return to; }

    private Integer km(State s, RoadNetwork net) {
        return net.neighbours(s.location()).get(to);
    }

    @Override
    public boolean isValid(State s, RoadNetwork net, TruckConfig cfg) {
        Integer km = km(s, net);
        return km != null && s.fuel() >= cfg.fuelFor(km);
    }

    @Override
    public int cost(State s, RoadNetwork net) { return 0; }

    @Override
    public State apply(State s, RoadNetwork net, TruckConfig cfg) {
        return s.drive(to, cfg.fuelFor(km(s, net)));
    }

    @Override
    public String describe(RoadNetwork net) {
        return "driveTo(" + net.station(to).name() + ")";
    }

    @Override
    public String explain(State s, RoadNetwork net, TruckConfig cfg) {
        int km = km(s, net);
        int burn = cfg.fuelFor(km);
        return "Drive " + net.station(s.location()).name() + "->" + net.station(to).name()
                + " (" + km + " km): burn " + burn + "L, leaving " + (s.fuel() - burn) + "L.";
    }

    @Override
    public String toString() { return describe0(); }

    private String describe0() { return "driveTo(#" + to + ")"; }
}
