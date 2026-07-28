package com.cs246.convoy;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Scenarios;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConvoyTest {

    private static State start(RoadNetwork net, TruckConfig cfg) {
        return new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());
    }

    @Test
    void aStarFillsAtCheapestStation() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        List<Action> plan = new AStarPlanner().plan(start(net, cfg), net, cfg,
                new MinPriceHeuristic(), DecisionLogger.SILENT);

        // start 20L, drive Start->A->B burns 10L (arrive with 10L), buy 20L at B ($1) = $20.
        assertEquals(20, AStarPlanner.cost(plan, start(net, cfg), net, cfg));
    }

    @Test
    void noPlanWhenBudgetTooSmall() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(15);
        List<Action> plan = new AStarPlanner().plan(start(net, cfg), net, cfg,
                new MinPriceHeuristic(), DecisionLogger.SILENT);

        assertNull(plan, "cheapest fill costs $20 > $15 budget");
    }

    @Test
    void agentReroutesWhenCheapStationClosed() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(Set.of(Scenarios.B), net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

        assertTrue(r.success());
        assertEquals(60, r.spent(), "forced to fill 30L at C ($2/L) = $60");
        assertTrue(r.replans() >= 1);
    }

    @Test
    void agentSucceedsWithNoSurprisesWhenAllOpen() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(Set.of(), net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

        assertTrue(r.success());
        assertEquals(20, r.spent());
        assertEquals(0, r.replans());
    }
}
