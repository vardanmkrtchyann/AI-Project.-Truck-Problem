package com.cs246.convoy.log;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Decorates another {@link DecisionLogger} while counting A* work.
 *
 * <p>One instance can be passed to {@code OnlineReplanningAgent.run}; its counters then include the
 * initial planning call and every later replan during that mission.</p>
 */
public final class CountingDecisionLogger implements DecisionLogger {

    private final DecisionLogger delegate;
    private long expandedStates;
    private long evaluatedActions;
    private long plansFound;
    private long noPlanEvents;

    public CountingDecisionLogger() {
        this(DecisionLogger.SILENT);
    }

    public CountingDecisionLogger(DecisionLogger delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    public long expandedStates() { return expandedStates; }
    public long evaluatedActions() { return evaluatedActions; }
    public long plansFound() { return plansFound; }
    public long noPlanEvents() { return noPlanEvents; }

    @Override
    public void expand(State s, int g, int h, int f) {
        expandedStates++;
        delegate.expand(s, g, h, f);
    }

    @Override
    public void evaluate(State s, Action a, int cost, int f, RoadNetwork net, TruckConfig cfg) {
        evaluatedActions++;
        delegate.evaluate(s, a, cost, f, net, cfg);
    }

    @Override
    public void planFound(List<Action> plan, int totalCost, RoadNetwork net) {
        plansFound++;
        delegate.planFound(plan, totalCost, net);
    }

    @Override
    public void noPlan() {
        noPlanEvents++;
        delegate.noPlan();
    }

    @Override
    public void execute(int step, State before, Action a, int cost,
                        RoadNetwork net, TruckConfig cfg) {
        delegate.execute(step, before, a, cost, net, cfg);
    }

    @Override
    public void worldChanged(Set<Integer> offline, RoadNetwork net) {
        delegate.worldChanged(offline, net);
    }

    @Override
    public void replan(State from, String reason, RoadNetwork net) {
        delegate.replan(from, reason, net);
    }

    @Override
    public void message(String m) {
        delegate.message(m);
    }
}
