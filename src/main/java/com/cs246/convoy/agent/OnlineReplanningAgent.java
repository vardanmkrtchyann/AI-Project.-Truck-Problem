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
 * Runs a mission in a stochastic {@link World} using online replanning.
 *
 * <p>The loop is deliberately simple and contains <em>no</em> probabilistic reasoning (no MDP, no
 * value iteration). It plans optimistically with A* over the stations it currently knows are online,
 * executes the next step, and &ndash; because driving is a movement step &ndash; lets the world
 * {@link World#tick() tick}. If that outage knocks out a station the current plan relied on, the plan
 * is thrown away and A* is run again from wherever the truck now stands.</p>
 */
public final class OnlineReplanningAgent {

    /** Mission outcome: success flag, what was actually done, dollars spent, replans, final state. */
    public record Result(boolean success, List<Action> executed, int spent, int replans, State finalState) { }

    private final AStarPlanner planner = new AStarPlanner();

    public Result run(World world, RoadNetwork net, TruckConfig cfg, Heuristic h, DecisionLogger log) {
        Set<Integer> known = new HashSet<>(world.destroyed());   // observe what is already offline
        State state = new State(net.startId(), cfg.startFuel(), cfg.budget(), known);

        List<Action> executed = new ArrayList<>();
        int spent = 0;
        int replans = 0;

        List<Action> plan = planner.plan(state, net, cfg, h, log);
        if (plan == null) { log.noPlan(); return new Result(false, executed, spent, replans, state); }
        log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
        Deque<Action> pending = new ArrayDeque<>(plan);

        while (!state.isGoal(cfg)) {
            Action next = pending.peekFirst();

            // Plan exhausted, or a fresh outage made the next step illegal -> replan from here.
            if (next == null || !next.isValid(state, net, cfg)) {
                replans++;
                log.replan(state, "plan broken by an outage; searching for a new route", net);
                plan = planner.plan(state, net, cfg, h, log);
                if (plan == null) { log.noPlan(); return new Result(false, executed, spent, replans, state); }
                log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
                pending = new ArrayDeque<>(plan);
                continue;
            }

            // Do the next action.
            pending.pollFirst();
            int cost = next.cost(state, net);
            log.execute(executed.size() + 1, state, next, cost, net, cfg);
            state = next.apply(state, net, cfg);
            executed.add(next);
            spent += cost;

            // Driving is a movement step: the world may take more stations offline afterwards.
            if (next instanceof DriveAction) {
                world.tick();
                Set<Integer> offline = world.destroyed();
                if (!offline.equals(state.closed())) {
                    log.worldChanged(offline, net);
                    state = state.withClosed(new HashSet<>(offline));
                    if (!remainingValid(state, pending, net, cfg)) {
                        pending.clear(); // outage broke the rest of the plan -> replan next loop
                    }
                }
            }
        }

        return new Result(true, executed, spent, replans, state);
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
