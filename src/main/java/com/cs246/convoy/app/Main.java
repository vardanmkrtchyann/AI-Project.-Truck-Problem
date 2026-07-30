package com.cs246.convoy.app;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.ConsoleLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Scenarios;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;

import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Presentation demo for the Truck Refueling Problem.
 *
 * <p>Four scenes: (1) optimal A* planning, (2) a deterministic mid-mission outage that forces a
 * replan, (3) the real stochastic environment across several random seeds, and (4) an infeasible
 * budget. Everything is deterministic search + online replanning &ndash; no MDP, no value iteration.</p>
 */
public final class Main {

    public static void main(String[] args) {
        title("TRUCK REFUELING PROBLEM  |  Informed A* + Online Replanning");
        System.out.println(" Fill the tank at minimum cost in a stochastic world where stations can");
        System.out.println(" go offline after any movement step. Deterministic search - no MDP.");

        scene1_plan();
        scene2_midMissionOutage();
        scene3_stochastic();
        scene4_infeasible();

        System.out.println();
        title("END OF DEMO");
    }

    /** Scene 1: plan optimally with A*, showing the reasoning. */
    private static void scene1_plan() {
        title("1 / 4  Optimal plan  (budget $65, all stations online)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        State start = new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());

        List<Action> plan = new AStarPlanner().plan(start, net, cfg, new MinPriceHeuristic(),
                new ConsoleLogger(true));

        System.out.println();
        System.out.println("  RESULT: cheapest plan costs $" + AStarPlanner.cost(plan, start, net, cfg));
        System.out.println("  Plan: " + describe(plan, net));
    }

    /** Scene 2: the cheap station B fails right after the truck commits, forcing a reroute. */
    private static void scene2_midMissionOutage() {
        title("2 / 4  Mid-mission outage  (budget $65, B fails after the first move)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);

        // Scripted so the demo is reproducible: B goes offline right after the truck drives Start->A.
        World world = World.scripted(List.of(Set.of(Scenarios.B)));
        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(world, net, cfg, new MinPriceHeuristic(), new ConsoleLogger(false));

        System.out.println();
        System.out.println("  RESULT: " + outcome(r, net));
        System.out.println("  First plan aimed at cheap B ($20). B went offline after the first");
        System.out.println("  drive (on World.tick()), so it rerouted A->C and filled at C ($40).");
    }

    /** Scene 3: the real stochastic environment, replayed over several seeds. */
    private static void scene3_stochastic() {
        title("3 / 4  Stochastic world  (budget $100, p=0.4 per station/step, max 2 outages)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(100);
        System.out.println("  Same map, different luck each run:");
        System.out.println();

        for (long seed = 1; seed <= 8; seed++) {
            World world = World.stochastic(Scenarios.failableStations(), 0.4, 2, seed);
            OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                    .run(world, net, cfg, new MinPriceHeuristic(), com.cs246.convoy.log.DecisionLogger.SILENT);
            System.out.printf("   seed %-2d | %-8s | spent $%-3d | replans %d | offline at end: %s%n",
                    seed, r.success() ? "SUCCESS" : "FAILED", r.spent(), r.replans(),
                    names(r.finalState().closed(), net));
        }
    }

    /** Scene 4: budget too small for any plan. */
    private static void scene4_infeasible() {
        title("4 / 4  Infeasible budget  (budget $15)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(15);
        State start = new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());

        List<Action> plan = new AStarPlanner().plan(start, net, cfg, new MinPriceHeuristic(),
                new ConsoleLogger(false));
        System.out.println();
        System.out.println("  RESULT: " + (plan == null
                ? "NO PLAN - cheapest fill costs $20, which exceeds the $15 budget."
                : "plan found (unexpected)"));
    }

    private static String outcome(OnlineReplanningAgent.Result r, RoadNetwork net) {
        return (r.success() ? "SUCCESS" : "FAILED") + "  |  spent $" + r.spent()
                + "  |  replans " + r.replans() + "  |  did: " + describe(r.executed(), net);
    }

    private static String describe(List<Action> plan, RoadNetwork net) {
        StringJoiner j = new StringJoiner(", ");
        for (Action a : plan) j.add(a.describe(net));
        return "[" + j + "]";
    }

    private static String names(Set<Integer> ids, RoadNetwork net) {
        if (ids.isEmpty()) return "(none)";
        StringJoiner j = new StringJoiner(", ");
        for (int id : ids) j.add(net.station(id).name());
        return j.toString();
    }

    private static void title(String t) {
        System.out.println();
        System.out.println("==================================================================");
        System.out.println(" " + t);
        System.out.println("==================================================================");
    }
}
