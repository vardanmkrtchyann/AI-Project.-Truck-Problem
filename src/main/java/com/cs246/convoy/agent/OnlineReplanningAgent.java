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

/** Runs a mission in a stochastic {@link World} using online replanning. */
public final class OnlineReplanningAgent {

    /**
     * Mission outcome. {@code planningNanos} includes the initial A* call and every later replan,
     * but excludes action execution and environment updates.
     */
    public record Result(
        boolean success,
        List<Action> executed,
        int spent,
        int replans,
        State finalState,
        FailureReason failureReason,
        long planningNanos
    ) { }

    private final AStarPlanner planner = new AStarPlanner();

    public Result run(World world, RoadNetwork net, TruckConfig cfg,
                      Heuristic h, DecisionLogger log) {
        Set<Integer> known = new HashSet<>(world.destroyed());
        State state = new State(net.startId(), cfg.startFuel(), cfg.budget(), known);

        List<Action> executed = new ArrayList<>();
        int spent = 0;
        int replans = 0;
        long planningNanos = 0;

        TimedPlan initial = timedPlan(state, net, cfg, h, log);
        planningNanos += initial.nanos();
        List<Action> plan = initial.actions();
        if (plan == null) {
            log.noPlan();
            return failed(executed, spent, replans, state,
                FailureReason.NO_INITIAL_PLAN, planningNanos);
        }
        log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
        Deque<Action> pending = new ArrayDeque<>(plan);

        while (!state.isGoal(cfg)) {
            Action next = pending.peekFirst();

            if (next == null || !next.isValid(state, net, cfg)) {
                replans++;
                log.replan(state, "plan broken by an outage; searching for a new route", net);
                TimedPlan replanned = timedPlan(state, net, cfg, h, log);
                planningNanos += replanned.nanos();
                plan = replanned.actions();
                if (plan == null) {
                    log.noPlan();
                    return failed(executed, spent, replans, state,
                        FailureReason.NO_PLAN_AFTER_OUTAGE, planningNanos);
                }
                log.planFound(plan, AStarPlanner.cost(plan, state, net, cfg), net);
                pending = new ArrayDeque<>(plan);
                continue;
            }

            pending.pollFirst();
            int cost = next.cost(state, net);
            log.execute(executed.size() + 1, state, next, cost, net, cfg);
            state = next.apply(state, net, cfg);
            executed.add(next);
            spent += cost;

            if (next instanceof DriveAction) {
                world.tick();
                Set<Integer> offline = world.destroyed();
                if (!offline.equals(state.closed())) {
                    log.worldChanged(offline, net);
                    state = state.withClosed(new HashSet<>(offline));
                    if (!remainingValid(state, pending, net, cfg)) {
                        pending.clear();
                    }
                }
            }
        }

        return new Result(true, List.copyOf(executed), spent, replans, state,
            FailureReason.NONE, planningNanos);
    }

    private TimedPlan timedPlan(State state, RoadNetwork net, TruckConfig cfg,
                                Heuristic h, DecisionLogger log) {
        long start = System.nanoTime();
        List<Action> actions = planner.plan(state, net, cfg, h, log);
        return new TimedPlan(actions, System.nanoTime() - start);
    }

    private Result failed(List<Action> executed, int spent, int replans, State state,
                          FailureReason reason, long planningNanos) {
        return new Result(false, List.copyOf(executed), spent, replans, state,
            reason, planningNanos);
    }

    private boolean remainingValid(State state, Deque<Action> pending,
                                   RoadNetwork net, TruckConfig cfg) {
        State s = state;
        for (Action a : pending) {
            if (!a.isValid(s, net, cfg)) return false;
            s = a.apply(s, net, cfg);
        }
        return true;
    }

    private record TimedPlan(List<Action> actions, long nanos) { }
}
