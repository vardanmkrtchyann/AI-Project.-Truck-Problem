package com.cs246.convoy;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Environments;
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
    void agentSucceedsWithNoOutages() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(World.fixed(Set.of()), net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

        assertTrue(r.success());
        assertEquals(20, r.spent());
        assertEquals(0, r.replans());
    }

    @Test
    void agentAvoidsStationKnownOfflineUpFront() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(World.fixed(Set.of(Scenarios.B)), net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

        // B gone from the start, so A* routes to the next-cheapest station C: Start->A->C, 20L @ $2 = $40.
        assertTrue(r.success());
        assertEquals(40, r.spent());
        assertEquals(0, r.replans(), "no replan needed: the outage was known before planning");
    }

    @Test
    void agentReplansWhenStationFailsMidMission() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        // B is knocked offline right after the first movement (Start->A), breaking the $20 plan.
        World world = World.scripted(List.of(Set.of(Scenarios.B)));
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(world, net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

        // Already committed to A, so it reroutes A->C and fills 20L @ $2 = $40.
        assertTrue(r.success());
        assertEquals(40, r.spent());
        assertTrue(r.replans() >= 1, "the mid-mission outage must trigger a replan");
    }

    @Test
    void stochasticMissionsStayConsistentAcrossManySeeds() {
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(100);
        for (long seed = 0; seed < 100; seed++) {
            World world = World.stochastic(Scenarios.failableStations(), 0.4, 2, seed);
            OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                    .run(world, net, cfg, new MinPriceHeuristic(), DecisionLogger.SILENT);

            // With at most 2 outages the truck can always reroute; the tank is either full or the
            // mission honestly failed, and it never overspends the budget.
            assertTrue(r.spent() <= cfg.budget(), "seed " + seed + " overspent");
            if (r.success()) {
                assertTrue(r.finalState().isGoal(cfg), "seed " + seed + " 'succeeded' without a full tank");
                assertTrue(r.spent() >= 20, "seed " + seed + " spent impossibly little");
            }
        }
    }

    @Test
    void everyEnvironmentHasKnownOptimalCostWhenAllOnline() {
        // Locks the deterministic optima used in the report tables.
        assertEquals(20, optimal(Environments.triangle()));
        assertEquals(20, optimal(Environments.chain()));
        assertEquals(20, optimal(Environments.star()));
        assertEquals(30, optimal(Environments.flatPrices()));
        assertEquals(28, optimal(Environments.distantCheap()));
        assertEquals(18, optimal(Environments.complexHub()));
    }

    @Test
    void everyEnvironmentSucceedsInFixedOpenWorld() {
        for (Environments.Env env : Environments.all()) {
            OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                    .run(World.fixed(Set.of()), env.network(), env.config(),
                            new MinPriceHeuristic(), DecisionLogger.SILENT);
            assertTrue(r.success(), env.id() + " should succeed with all stations online");
            assertEquals(0, r.replans(), env.id());
        }
    }

    private static int optimal(Environments.Env env) {
        State s = start(env.network(), env.config());
        List<Action> plan = new AStarPlanner().plan(s, env.network(), env.config(),
                new MinPriceHeuristic(), DecisionLogger.SILENT);
        return AStarPlanner.cost(plan, s, env.network(), env.config());
    }
}
