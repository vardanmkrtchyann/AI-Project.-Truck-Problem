package com.cs246.convoy.search;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.action.BuyFuelAction;
import com.cs246.convoy.action.DriveAction;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Informed A* search. It orders states by f = g + h, where g is the dollars spent so far and h is a
 * {@link Heuristic} estimate of the dollars still to spend, and stops when it first removes a goal
 * state from the frontier — which, with an admissible heuristic, is a minimum-cost plan.
 *
 * <p>This is plain deterministic least-cost search: no probabilities, no value iteration.</p>
 */
public final class AStarPlanner {

    /** A node in the search tree; keeps a back-pointer so the plan can be rebuilt. */
    private record Node(State state, Node parent, Action action, int g, int f)
            implements Comparable<Node> {
        public int compareTo(Node o) {
            int byF = Integer.compare(f, o.f);
            // Tie-break: prefer the node with more progress (larger g), which yields tidy plans
            // (e.g. "buy 30L at once" instead of splitting the buy across free back-and-forth drives).
            return byF != 0 ? byF : Integer.compare(o.g, g);
        }
    }

    /**
     * @return the optimal action sequence, or {@code null} if the goal is unreachable within budget.
     *         An empty list means the start is already a goal.
     */
    public List<Action> plan(State start, RoadNetwork net, TruckConfig cfg,
                             Heuristic h, DecisionLogger log) {
        PriorityQueue<Node> open = new PriorityQueue<>();
        Map<State, Integer> bestG = new HashMap<>();
        Set<State> closed = new HashSet<>();

        open.add(new Node(start, null, null, 0, h.estimate(start, net, cfg)));
        bestG.put(start, 0);

        while (!open.isEmpty()) {
            Node node = open.poll();
            State s = node.state();
            if (closed.contains(s)) continue;
            if (node.g() > bestG.getOrDefault(s, Integer.MAX_VALUE)) continue;

            if (s.isGoal(cfg)) return rebuild(node);

            closed.add(s);
            log.expand(s, node.g(), node.f() - node.g(), node.f());

            for (Action a : successors(s, net, cfg)) {
                int g2 = node.g() + a.cost(s, net);
                State next = a.apply(s, net, cfg);
                if (closed.contains(next)) continue;
                if (g2 >= bestG.getOrDefault(next, Integer.MAX_VALUE)) continue;

                int f2 = g2 + h.estimate(next, net, cfg);
                bestG.put(next, g2);
                open.add(new Node(next, node, a, g2, f2));
                log.evaluate(s, a, a.cost(s, net), f2, net, cfg);
            }
        }
        return null; // frontier exhausted, no plan
    }

    /** Total dollar cost of replaying a plan from a start state. */
    public static int cost(List<Action> plan, State start, RoadNetwork net, TruckConfig cfg) {
        int total = 0;
        State s = start;
        for (Action a : plan) {
            total += a.cost(s, net);
            s = a.apply(s, net, cfg);
        }
        return total;
    }

    // --- helpers ---------------------------------------------------------------------------------

    /** All legal actions from a state (buys in fuelStep multiples, largest first; then drives). */
    private List<Action> successors(State s, RoadNetwork net, TruckConfig cfg) {
        List<Action> out = new ArrayList<>();
        int step = cfg.fuelStep();
        Station here = net.station(s.location());
        boolean canBuy = here.sellsFuel() && !s.isClosed(here.id());

        if (canBuy) {
            for (int k = floor(cfg.tankCapacity() - s.fuel(), step); k >= step; k -= step) {
                Action a = new BuyFuelAction(k);
                if (a.isValid(s, net, cfg)) out.add(a);
            }
        }
        for (int neighbour : net.neighbours(s.location()).keySet()) {
            Action a = new DriveAction(neighbour);
            if (a.isValid(s, net, cfg)) out.add(a);
        }
        return out;
    }

    private static int floor(int value, int step) {
        return value < 0 ? 0 : (value / step) * step;
    }

    private List<Action> rebuild(Node goal) {
        List<Action> plan = new ArrayList<>();
        for (Node n = goal; n.parent() != null; n = n.parent()) {
            plan.add(n.action());
        }
        Collections.reverse(plan);
        return plan;
    }
}
