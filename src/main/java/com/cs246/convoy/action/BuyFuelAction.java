package com.cs246.convoy.action;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

/** Buy fuel into the tank at the current open station. This is the only way to make progress. */
// do not change it into a static class. Our agent needs to have a list of his actions which are gonna be objects
// unless you have a better design option
public final class BuyFuelAction implements Action {

    private final int liters;

    public BuyFuelAction(int liters) { this.liters = liters; }

    public int liters() { return liters; }

    @Override
    public boolean isValid(State s, RoadNetwork net, TruckConfig cfg) {
        Station here = net.station(s.location());
        if (!here.sellsFuel() || s.isClosed(here.id())) return false;
        if (s.fuel() + liters > cfg.tankCapacity()) return false; // can't overfill the tank
        return cost(s, net) <= s.budgetLeft();
    }

    @Override
    public int cost(State s, RoadNetwork net) {
        return liters * net.station(s.location()).pricePerLiter();
    }

    @Override
    public State apply(State s, RoadNetwork net, TruckConfig cfg) {
        return s.buy(liters, cost(s, net));
    }

    @Override
    public String describe(RoadNetwork net) { return "buyFuel(" + liters + "L)"; }

    @Override
    public String explain(State s, RoadNetwork net, TruckConfig cfg) {
        Station here = net.station(s.location());
        return "Buy " + liters + "L at " + here.name() + " ($" + here.pricePerLiter() + "/L) = $"
                + cost(s, net) + ": fuel " + s.fuel() + "L -> " + (s.fuel() + liters) + "L of "
                + cfg.tankCapacity() + "L tank.";
    }
}
