package com.cs246.convoy;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.EnvironmentFactory;
import com.cs246.convoy.scenario.EnvironmentFactory.Spec;
import com.cs246.convoy.scenario.EnvironmentFactory.Topology;
import com.cs246.convoy.scenario.Environments;
import com.cs246.convoy.scenario.Environments.Env;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Coverage for {@link EnvironmentFactory}: structural checks on large maps and repeated
 * stochastic / deterministic mission runs.
 */
class EnvironmentFactoryTest {

    private static State start(RoadNetwork net, TruckConfig cfg) {
        return new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());
    }

    @Test
    void randomFactoryIsDeterministicForSameSeed() {
        Env a = EnvironmentFactory.random(42L, 80, 120);
        Env b = EnvironmentFactory.random(42L, 80, 120);

        assertEquals(a.id(), b.id());
        assertEquals(a.network().stations().size(), b.network().stations().size());
        assertEquals(a.failable(), b.failable());
        assertEquals(a.config().tankCapacity(), b.config().tankCapacity());
        assertEquals(a.config().budget(), b.config().budget());
        assertEquals(countEdges(a.network()), countEdges(b.network()));
    }

    @Test
    void randomFactoryProducesDifferentMapsForDifferentSeeds() {
        Env a = EnvironmentFactory.random(1L, 100, 100);
        Env b = EnvironmentFactory.random(2L, 100, 100);
        // Same size, but wiring / prices / truck params should differ for almost all seeds.
        assertEquals(100, a.network().stations().size());
        assertEquals(100, b.network().stations().size());
        assertFalse(a.id().equals(b.id()));
    }

    @Test
    void eachTopologyBuildsConnectedNetworkWithSellers() {
        for (Topology topology : Topology.values()) {
            Env env = EnvironmentFactory.create(
                    Spec.largeDefaults(topology, 64, topology.ordinal() + 10L)
                            .withId("T-" + topology.name())
                            .withTitle(topology.name())
                            .withDescription("topology smoke test"));
            assertEquals(64, env.network().stations().size(), topology.name());
            assertTrue(hasSeller(env.network()), topology.name() + " needs a seller");
            assertTrue(isConnected(env.network()), topology.name() + " must be connected");
            assertFalse(env.failable().isEmpty(), topology.name());
        }
    }

    @Test
    void largeSuiteHasAtLeastThousandNodesAndDistinctSetups() {
        List<Env> large = EnvironmentFactory.largeSuite();
        assertTrue(large.size() >= 5, "expected several large environments");

        Set<String> ids = new HashSet<>();
        Set<String> shapes = new HashSet<>();
        for (Env env : large) {
            int n = env.network().stations().size();
            assertTrue(n >= 1000, env.id() + " has only " + n + " nodes");
            assertTrue(ids.add(env.id()), "duplicate id " + env.id());
            assertTrue(hasSeller(env.network()), env.id());
            assertTrue(isConnected(env.network()), env.id());
            assertTrue(env.maxOutages() >= 0, env.id());
            shapes.add(env.id().split("-")[1]); // chain/star/grid/...
        }
        assertTrue(shapes.size() >= 4, "large suite should cover several distinct setups");
    }

    @Test
    void largeEnvironmentsSucceedWithAllStationsOnline() {
        for (Env env : EnvironmentFactory.largeSuite()) {
            OnlineReplanningAgent.Result r = new OnlineReplanningAgent().run(
                    World.fixed(Set.of()), env.network(), env.config(),
                    new MinPriceHeuristic(), DecisionLogger.SILENT);
            assertTrue(r.success(), env.id() + " should succeed with all stations online");
            assertEquals(0, r.replans(), env.id());
            assertTrue(r.finalState().isGoal(env.config()), env.id());
        }
    }

    @Test
    void largeEnvironmentsHaveFiniteAllOpenPlan() {
        for (Env env : EnvironmentFactory.largeSuite()) {
            State s = start(env.network(), env.config());
            List<Action> plan = new AStarPlanner().plan(s, env.network(), env.config(),
                    new MinPriceHeuristic(), DecisionLogger.SILENT);
            assertNotNull(plan, env.id() + " must have an all-open plan");
            assertTrue(AStarPlanner.cost(plan, s, env.network(), env.config()) >= 0, env.id());
        }
    }

    @Test
    void largeEnvironmentsSurviveRepeatedStochasticRuns() {
        // Multiple seeds per large map — mirrors how ExperimentRunner sweeps environments.
        for (Env env : EnvironmentFactory.largeSuite()) {
            int successes = 0;
            int runs = 25;
            double p = 0.3;
            int g = Math.min(env.maxOutages(), Math.max(1, env.failable().size() / 4));
            for (long seed = 0; seed < runs; seed++) {
                World world = World.stochastic(env.failable(), p, g, seed);
                OnlineReplanningAgent.Result r = new OnlineReplanningAgent().run(
                        world, env.network(), env.config(),
                        new MinPriceHeuristic(), DecisionLogger.SILENT);
                assertTrue(r.spent() <= env.config().budget(),
                        env.id() + " seed " + seed + " overspent");
                if (r.success()) {
                    successes++;
                    assertTrue(r.finalState().isGoal(env.config()),
                            env.id() + " seed " + seed);
                }
            }
            assertTrue(successes >= 1,
                    env.id() + " expected at least one success across " + runs + " seeds");
        }
    }

    @Test
    void manyRandomEnvironmentsStayConsistentAcrossSeeds() {
        // Factory builds fresh random maps; each is exercised over several world seeds.
        int maps = 12;
        int seedsPerMap = 20;
        int solvableMaps = 0;

        for (long mapSeed = 0; mapSeed < maps; mapSeed++) {
            Env env = EnvironmentFactory.random(1_000 + mapSeed, 40, 80);
            assertTrue(env.network().stations().size() >= 40, env.id());
            assertTrue(isConnected(env.network()), env.id());

            OnlineReplanningAgent.Result open = new OnlineReplanningAgent().run(
                    World.fixed(Set.of()), env.network(), env.config(),
                    new MinPriceHeuristic(), DecisionLogger.SILENT);
            if (!open.success()) {
                // Random truck/price draws can occasionally be infeasible; skip stochastic sweep.
                continue;
            }
            solvableMaps++;

            for (long seed = 0; seed < seedsPerMap; seed++) {
                int g = Math.min(env.maxOutages(), env.failable().size());
                World world = World.stochastic(env.failable(), 0.35, g, seed);
                OnlineReplanningAgent.Result r = new OnlineReplanningAgent().run(
                        world, env.network(), env.config(),
                        new MinPriceHeuristic(), DecisionLogger.SILENT);
                assertTrue(r.spent() <= env.config().budget(),
                        env.id() + " seed " + seed + " overspent");
                if (r.success()) {
                    assertTrue(r.finalState().isGoal(env.config()), env.id() + " seed " + seed);
                }
            }
        }
        assertTrue(solvableMaps >= maps / 2,
                "expected most random maps to be solvable all-open; got " + solvableMaps);
    }

    @Test
    void environmentsLargeDelegatesToFactory() {
        List<Env> viaEnv = Environments.large();
        List<Env> viaFactory = EnvironmentFactory.largeSuite();
        assertEquals(viaFactory.size(), viaEnv.size());
        for (int i = 0; i < viaEnv.size(); i++) {
            assertEquals(viaFactory.get(i).id(), viaEnv.get(i).id());
            assertEquals(viaFactory.get(i).network().stations().size(),
                    viaEnv.get(i).network().stations().size());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Graph helpers
    // ---------------------------------------------------------------------------------------------

    private static boolean allNonStartStationsSell(RoadNetwork net) {
        for (Station s : net.stations()) {
            if (s.id() == net.startId()) {
                if (s.sellsFuel()) return false;
            } else if (!s.sellsFuel()) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasSeller(RoadNetwork net) {
        return allNonStartStationsSell(net);
    }

    private static int countEdges(RoadNetwork net) {
        int edges = 0;
        for (Station s : net.stations()) {
            edges += net.neighbours(s.id()).size();
        }
        return edges / 2;
    }

    /** Undirected BFS connectivity check from Start. */
    private static boolean isConnected(RoadNetwork net) {
        Set<Integer> seen = new HashSet<>();
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        int start = net.startId();
        q.add(start);
        seen.add(start);
        while (!q.isEmpty()) {
            int u = q.removeFirst();
            Map<Integer, Integer> nbrs = net.neighbours(u);
            if (nbrs == null) continue;
            for (int v : nbrs.keySet()) {
                if (seen.add(v)) q.add(v);
            }
        }
        return seen.size() == net.stations().size();
    }
}
