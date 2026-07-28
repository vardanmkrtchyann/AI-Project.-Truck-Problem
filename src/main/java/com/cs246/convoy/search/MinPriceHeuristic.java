package com.cs246.convoy.search;

import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

/**
 * Admissible heuristic:
 * <pre>h(s) = (liters still needed to fill the tank) * (cheapest price among open selling stations)</pre>
 * At least {@code capacity - fuel} more liters must be bought to fill the tank (driving only burns
 * more), and none can cost less than the cheapest available price, so this never overestimates the
 * true remaining cost.
 */
public final class MinPriceHeuristic implements Heuristic {

    @Override
    public int estimate(State s, RoadNetwork net, TruckConfig cfg) {
        int need = cfg.tankCapacity() - s.fuel();
        if (need <= 0) return 0;

        int cheapest = Integer.MAX_VALUE;
        for (Station st : net.stations()) {
            if (st.sellsFuel() && !s.isClosed(st.id())) {
                cheapest = Math.min(cheapest, st.pricePerLiter());
            }
        }
        if (cheapest == Integer.MAX_VALUE) return Integer.MAX_VALUE / 4; // nowhere left to buy
        return need * cheapest;
    }

    @Override
    public String name() { return "min-price"; }
}
