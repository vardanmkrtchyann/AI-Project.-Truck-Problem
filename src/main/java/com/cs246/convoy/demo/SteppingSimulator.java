package com.cs246.convoy.demo;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.action.BuyFuelAction;
import com.cs246.convoy.action.DriveAction;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.RoadNetwork;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.Station;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Step-by-step mission driver used by the visual demo.
 * Each {@link #next()} call advances one real backend event (plan / act / tick / replan).
 */
public final class SteppingSimulator {

    public record Frame(
            String phase,
            String text,
            String tone,
            int locId,
            String locName,
            int fuel,
            int capacity,
            int spent,
            int budget,
            int replans,
            List<Integer> offline,
            Integer targetId,
            Integer nextHopId,
            List<String> planLines,
            List<String> rollLines,
            boolean finished,
            boolean success
    ) { }

    private enum Mode { NEED_INITIAL_PLAN, READY_TO_ACT, AFTER_DRIVE_TICK, DONE }

    private final RoadNetwork net;
    private final TruckConfig cfg;
    private final World world;
    private final AStarPlanner planner = new AStarPlanner();
    private final MinPriceHeuristic heuristic = new MinPriceHeuristic();

    private State state;
    private Deque<Action> pending = new ArrayDeque<>();
    private int spent;
    private int replans;
    private Mode mode = Mode.NEED_INITIAL_PLAN;
    private boolean success;
    private Frame lastFrame;
    private int stepIndex;

    public SteppingSimulator(RoadNetwork net, TruckConfig cfg, World world) {
        this.net = net;
        this.cfg = cfg;
        this.world = world;
        this.state = new State(net.startId(), cfg.startFuel(), cfg.budget(),
                new HashSet<>(world.destroyed()));
        this.spent = 0;
        this.replans = 0;
        this.lastFrame = snapshot("Start",
                "Java backend ready. Press Next to run real A* on the current offline set.",
                "", List.of());
    }

    public Frame current() { return lastFrame; }

    public Frame next() {
        if (mode == Mode.DONE) return lastFrame;
        stepIndex++;

        if (mode == Mode.NEED_INITIAL_PLAN || (mode == Mode.READY_TO_ACT && needsReplan())) {
            return doPlan(mode == Mode.NEED_INITIAL_PLAN ? "Initial A* plan" : "Replan after outage");
        }

        if (mode == Mode.AFTER_DRIVE_TICK) {
            return afterTickReplanCheck();
        }

        // READY_TO_ACT
        Action next = pending.peekFirst();
        if (next == null || !next.isValid(state, net, cfg)) {
            return doPlan("Replan (plan empty or illegal)");
        }

        pending.pollFirst();
        int cost = next.cost(state, net);
        State before = state;
        state = next.apply(state, net, cfg);
        spent += cost;

        if (next instanceof DriveAction) {
            mode = Mode.AFTER_DRIVE_TICK;
            lastFrame = snapshot("Execute drive",
                    next.explain(before, net, cfg) + " [Java DriveAction]",
                    "",
                    planLines(),
                    List.of(),
                    peekNextHop(),
                    inferTargetId());
            return lastFrame;
        }

        // buy
        if (state.isGoal(cfg)) {
            mode = Mode.DONE;
            success = true;
            lastFrame = snapshot("Buy & goal",
                    next.explain(before, net, cfg) + " Mission SUCCESS via Java backend.",
                    "goal", planLines(), List.of(), null, state.location());
            return lastFrame;
        }

        lastFrame = snapshot("Execute buy",
                next.explain(before, net, cfg),
                "", planLines(), List.of(), null, inferTargetId());
        return lastFrame;
    }

    private boolean needsReplan() {
        Action next = pending.peekFirst();
        return next == null || !next.isValid(state, net, cfg);
    }

    private Frame doPlan(String phase) {
        if (mode != Mode.NEED_INITIAL_PLAN) replans++;
        List<Action> plan = planner.plan(state, net, cfg, heuristic, DecisionLogger.SILENT);
        if (plan == null) {
            mode = Mode.DONE;
            success = false;
            lastFrame = snapshot("Failed",
                    "A* found no affordable plan from here (Java AStarPlanner returned null).",
                    "outage", List.of(), List.of(), null, null);
            return lastFrame;
        }
        pending = new ArrayDeque<>(plan);
        mode = Mode.READY_TO_ACT;
        int planCost = AStarPlanner.cost(plan, state, net, cfg);
        Integer target = inferTargetId();
        String targetName = target == null ? "?" : net.station(target).name();
        lastFrame = snapshot(phase,
                "Java A* produced a plan costing $" + planCost
                        + ". Current optimal fill target: " + targetName + ".",
                phase.startsWith("Replan") ? "replan" : "",
                planLines(), List.of(), peekNextHop(), target);
        return lastFrame;
    }

    private Frame afterTickReplanCheck() {
        world.tick();
        List<String> rolls = formatRolls(world.lastTickRolls());
        Set<Integer> offline = world.destroyed();
        boolean changed = !offline.equals(state.closed());
        if (changed) {
            state = state.withClosed(new HashSet<>(offline));
        }

        String text;
        String tone = "roll";
        if (!changed) {
            text = "World.tick() ran (Java). Offline set unchanged.";
        } else {
            text = "World.tick() ran (Java). Offline set updated — see probability rolls.";
            tone = "outage";
        }

        boolean broken = !remainingValid(state, pending, net, cfg);
        lastFrame = snapshot("Probability tick", text, tone, planLines(), rolls,
                peekNextHop(), inferTargetId());

        if (broken) {
            pending.clear();
            mode = Mode.READY_TO_ACT; // next next() will replan
            // Annotate frame that replan is required
            lastFrame = snapshot("Probability tick",
                    text + " Current plan is now INVALID. Next step will replan with A*.",
                    "outage", planLines(), rolls, peekNextHop(), inferTargetId());
        } else {
            mode = Mode.READY_TO_ACT;
        }

        if (state.isGoal(cfg)) {
            mode = Mode.DONE;
            success = true;
        }
        return lastFrame;
    }

    private Integer peekNextHop() {
        Action a = pending.peekFirst();
        if (a instanceof DriveAction d) return d.to();
        return null;
    }

    private Integer inferTargetId() {
        State s = state;
        for (Action a : pending) {
            if (a instanceof BuyFuelAction) return s.location();
            if (!a.isValid(s, net, cfg)) break;
            s = a.apply(s, net, cfg);
        }
        return null;
    }

    private List<String> planLines() {
        List<String> lines = new ArrayList<>();
        int i = 1;
        State s = state;
        for (Action a : pending) {
            lines.add((i++) + ". " + a.describe(net));
            if (a.isValid(s, net, cfg)) s = a.apply(s, net, cfg);
        }
        if (lines.isEmpty()) lines.add("(empty)");
        return lines;
    }

    private List<String> formatRolls(List<World.TickRoll> rolls) {
        List<String> out = new ArrayList<>();
        for (World.TickRoll r : rolls) {
            Station st = net.station(r.stationId());
            String name = st == null ? ("#" + r.stationId()) : st.name();
            out.add(name + ": " + r.detail());
        }
        return out;
    }

    private boolean remainingValid(State st, Deque<Action> plan, RoadNetwork network, TruckConfig config) {
        State s = st;
        for (Action a : plan) {
            if (!a.isValid(s, network, config)) return false;
            s = a.apply(s, network, config);
        }
        return true;
    }

    private Frame snapshot(String phase, String text, String tone,
                           List<String> plan, List<String> rolls,
                           Integer nextHop, Integer target) {
        return new Frame(phase, text, tone,
                state.location(), net.station(state.location()).name(),
                state.fuel(), cfg.tankCapacity(), spent, cfg.budget(), replans,
                List.copyOf(state.closed()), target, nextHop, plan, rolls,
                mode == Mode.DONE, success);
    }

    private Frame snapshot(String phase, String text, String tone, List<String> rolls) {
        return snapshot(phase, text, tone, planLines(), rolls, peekNextHop(), inferTargetId());
    }

    public Map<String, Object> graphPayload(Map<Integer, double[]> layout) {
        List<Map<String, Object>> stations = new ArrayList<>();
        for (Station st : net.stations()) {
            double[] xy = layout.getOrDefault(st.id(), new double[]{100, 100});
            stations.add(Map.of(
                    "id", st.id(),
                    "name", st.name(),
                    "sells", st.sellsFuel(),
                    "price", st.pricePerLiter(),
                    "x", xy[0],
                    "y", xy[1]
            ));
        }
        List<Map<String, Object>> edges = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Station st : net.stations()) {
            for (var e : net.neighbours(st.id()).entrySet()) {
                int a = st.id(), b = e.getKey();
                String key = Math.min(a, b) + "-" + Math.max(a, b);
                if (!seen.add(key)) continue;
                edges.add(Map.of("a", a, "b", b, "km", e.getValue()));
            }
        }
        return Map.of("stations", stations, "edges", edges);
    }

    public String offlineNames() {
        return state.closed().stream()
                .map(id -> net.station(id).name())
                .sorted()
                .collect(Collectors.joining(", "));
    }
}
