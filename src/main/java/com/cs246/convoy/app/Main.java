package com.cs246.convoy.app;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.log.ConsoleLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Scenarios;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;

import java.util.List;
import java.util.Set;

/**
 * Presentation demo for the Truck Refueling Problem:
 * optimal A* planning, online replanning when a station is closed, and an infeasible budget case.
 */
public final class Main {

    public static void main(String[] args) {
        title("TRUCK REFUELING PROBLEM  |  Informed A* + Online Replanning");
        System.out.println(" Fill the tank at minimum cost. Closed stations force a replan.");
        System.out.println(" Deterministic search — no MDP, no value iteration.");

        scene1_plan();
        scene2_replanning();
        scene3_infeasible();

        System.out.println();
        title("END OF DEMO");
    }

    /** Scene 1: plan optimally with A*, showing the reasoning. */
    private static void scene1_plan() {
        title("1 / 3  Optimal plan  (budget $65, all stations open)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);
        State start = new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());

        List<Action> plan = new AStarPlanner().plan(start, net, cfg, new MinPriceHeuristic(),
                new ConsoleLogger(true));

        System.out.println();
        System.out.println("  RESULT: cheapest plan costs $"
                + AStarPlanner.cost(plan, start, net, cfg));
        System.out.println("  Plan:");
        plan.forEach(a -> System.out.println("    - " + a.describe(net)));
    }

    /** Scene 2: the cheap station B is secretly closed, so the agent reroutes at run time. */
    private static void scene2_replanning() {
        title("2 / 3  Online replanning  (budget $65, station B secretly CLOSED)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(65);

        OnlineReplanningAgent.Result r = new OnlineReplanningAgent()
                .run(Set.of(Scenarios.B), net, cfg, new MinPriceHeuristic(), new ConsoleLogger(false));

        System.out.println();
        System.out.println("  RESULT: " + (r.success() ? "SUCCESS" : "FAILED")
                + "  |  spent $" + r.spent() + "  |  replans " + r.replans());
        System.out.println("  First plan targeted B ($20). After sensing B closed, filled at C ($60).");
    }

    /** Scene 3: budget too small for any plan. */
    private static void scene3_infeasible() {
        title("3 / 3  Infeasible budget  (budget $15)");
        RoadNetwork net = Scenarios.network();
        TruckConfig cfg = Scenarios.config(15);
        State start = new State(net.startId(), cfg.startFuel(), cfg.budget(), Set.of());

        List<Action> plan = new AStarPlanner().plan(start, net, cfg, new MinPriceHeuristic(),
                new ConsoleLogger(false));
        System.out.println();
        System.out.println("  RESULT: " + (plan == null
                ? "NO PLAN — cheapest fill costs $20, which exceeds the $15 budget."
                : "plan found (unexpected)"));
    }

    private static void title(String t) {
        System.out.println();
        System.out.println("==================================================================");
        System.out.println(" " + t);
        System.out.println("==================================================================");
    }
}
