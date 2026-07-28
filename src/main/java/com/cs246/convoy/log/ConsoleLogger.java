package com.cs246.convoy.log;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Prints the agent's reasoning to stdout. With {@code verbose=true} it also prints every A* node
 * expansion and action it evaluates; otherwise it prints only the high-level milestones.
 */
public final class ConsoleLogger implements DecisionLogger {

    private final boolean verbose;

    public ConsoleLogger(boolean verbose) { this.verbose = verbose; }

    @Override
    public void expand(State s, int g, int h, int f) {
        if (verbose) System.out.println("  [A*] expand " + s + "  (g=$" + g + " h=$" + h + " f=$" + f + ")");
    }

    @Override
    public void evaluate(State s, Action a, int cost, int f, RoadNetwork net, TruckConfig cfg) {
        if (verbose) System.out.println("        try " + a.describe(net) + "  cost $" + cost
                + ", f=$" + f + "  | " + a.explain(s, net, cfg));
    }

    @Override
    public void planFound(List<Action> plan, int totalCost, RoadNetwork net) {
        System.out.println("  [PLAN] cost $" + totalCost + ":");
        int i = 1;
        for (Action a : plan) System.out.println("         " + (i++) + ". " + a.describe(net));
    }

    @Override
    public void noPlan() {
        System.out.println("  [PLAN] no plan exists from here within budget.");
    }

    @Override
    public void execute(int step, State before, Action a, int cost, RoadNetwork net, TruckConfig cfg) {
        System.out.println("  [DO #" + step + "] " + a.describe(net) + " (cost $" + cost + ")");
        System.out.println("          why: " + a.explain(before, net, cfg));
    }

    @Override
    public void worldChanged(Set<Integer> offline, RoadNetwork net) {
        StringJoiner names = new StringJoiner(", ");
        for (int id : offline) names.add(net.station(id).name());
        System.out.println("  [OUTAGE] stations now offline: [" + names + "]");
    }

    @Override
    public void replan(State from, String reason, RoadNetwork net) {
        System.out.println("  [REPLAN] " + reason);
    }

    @Override
    public void message(String m) {
        System.out.println("  " + m);
    }
}
