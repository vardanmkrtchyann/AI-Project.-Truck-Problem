package com.cs246.convoy.agent;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.action.DriveAction;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.Heuristic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Runs a mission with online replanning: plan with A* over current beliefs, act, and whenever the
 * truck arrives somewhere and senses a station is actually closed (breaking the plan), update the
 * belief and replan from where it stands.
 *
 * <p>The agent starts out assuming every station is open; {@code actuallyClosed} is the hidden truth
 * it discovers only by arriving at a node.</p>
 */
public final class OnlineReplanningAgent {

    /** Mission result: did it succeed, what did it actually do, what did it spend, how often replan. */
    public record Result(boolean success, List<Action> executed, int spent, int replans) { }

    private final AStarPlanner planner = new AStarPlanner();

    public Result run(Set<Integer> actuallyClosed, RoadNetwork net, TruckConfig cfg,
                      Heuristic h, DecisionLogger log) {
        Set<Integer> belief = new HashSet<>();
        State state = new State(net.startId(), cfg.startFuel(), cfg.budget(), belief);
        state = sense(state, actuallyClosed, belief, log, net);

        List<Action> executed = new ArrayList<>();
        int spent = 0;
        int replans = 0;

        List<Action> plan = planner.plan(state, net, cfg, h, log);
        if (plan == null) { log.noPlan(); return new Result(false, executed, spent, replans); }
        log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
        Deque<Action> pending = new ArrayDeque<>(plan);

        while (!state.isGoal(cfg)) {
            Action next = pending.peekFirst();

            // Need a new plan? (plan finished early, or new info made the next step illegal)
            if (next == null || !next.isValid(state, net, cfg)) {
                replans++;
                log.replan(state, "current plan no longer works; searching again", net);
                plan = planner.plan(state, net, cfg, h, log);
                if (plan == null) { log.noPlan(); return new Result(false, executed, spent, replans); }
                log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
                pending = new ArrayDeque<>(plan);
                continue;
            }

            // Do the action.
            pending.pollFirst();
            int cost = next.cost(state, net);
            log.execute(executed.size() + 1, state, next, cost, net, cfg);
            state = next.apply(state, net, cfg);
            executed.add(next);
            spent += cost;

            // On arrival, sense the node; if that breaks the rest of the plan, replan next loop.
            if (next instanceof DriveAction) {
                State updated = sense(state, actuallyClosed, belief, log, net);
                boolean newInfo = !updated.closed().equals(state.closed());
                state = updated;
                if (newInfo && !remainingValid(state, pending, net, cfg)) {
                    pending.clear(); // force a replan on the next iteration
                }
            }
        }

        return new Result(true, executed, spent, replans);
    }

    /** Sense the current node; if newly discovered closed, add to belief and refresh the state. */
    private State sense(State state, Set<Integer> actuallyClosed, Set<Integer> belief,
                        DecisionLogger log, RoadNetwork net) {
        int loc = state.location();
        boolean closed = actuallyClosed.contains(loc);
        boolean newlyFound = closed && !belief.contains(loc);
        log.sense(loc, closed, newlyFound, net);
        if (newlyFound) {
            belief.add(loc);
            return state.withClosed(new HashSet<>(belief));
        }
        return state;
    }

    /** Would the rest of the plan still be legal from the current state? */
    private boolean remainingValid(State state, Deque<Action> pending, RoadNetwork net, TruckConfig cfg) {
        State s = state;
        for (Action a : pending) {
            if (!a.isValid(s, net, cfg)) return false;
            s = a.apply(s, net, cfg);
        }
        return true;
    }
}
