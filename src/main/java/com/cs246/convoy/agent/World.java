package com.cs246.convoy.agent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * The (stochastic) environment the truck lives in.
 *
 * <p>Stations can go <em>offline</em> during a mission (think: a disaster/outage takes a fuel depot
 * out of service). The world is dynamic and uncertain: after every movement step the agent takes,
 * each still-standing station has an independent probability of failing, up to a maximum of
 * {@code G} total failures. A station that goes offline stays offline for refueling, but roads still
 * work: the truck may drive through it as a waypoint and buy elsewhere.</p>
 *
 * <p>The agent does not know the future. It can only observe the current set of offline stations
 * (via {@link #offline()} / {@link #destroyed()}) and replan when its plan breaks. Three flavours are provided:</p>
 * <ul>
 *   <li>{@link #fixed(Set)} &ndash; a deterministic world (no new outages), for a clean baseline.</li>
 *   <li>{@link #stochastic(Collection, double, int, long)} &ndash; the real, random environment.</li>
 *   <li>{@link #scripted(List)} &ndash; a fixed schedule of outages, for reproducible demos/tests.</li>
 * </ul>
 */
public final class World {

    /** One probability / script decision from the most recent {@link #tick()}. */
    public record TickRoll(int stationId, double roll, boolean failed, String detail) { }

    private final Set<Integer> destroyed = new HashSet<>();
    private final List<Integer> candidates;      // stations that may fail
    private final double outageProb;             // per-station probability, per movement step
    private final int maxDestroyed;              // G: cap on total failures
    private final Random rng;                     // null unless stochastic
    private final Deque<Set<Integer>> schedule;   // null unless scripted
    private List<TickRoll> lastTickRolls = List.of();

    private World(Collection<Integer> initialDestroyed, Collection<Integer> candidates,
                  double outageProb, int maxDestroyed, Random rng, Deque<Set<Integer>> schedule) {
        this.destroyed.addAll(initialDestroyed);
        this.candidates = new ArrayList<>(candidates);
        this.outageProb = outageProb;
        this.maxDestroyed = maxDestroyed;
        this.rng = rng;
        this.schedule = schedule;
    }

    /** A static world: whatever is offline at the start stays that way, nothing new ever fails. */
    public static World fixed(Set<Integer> offline) {
        return new World(offline, List.of(), 0.0, 0, null, null);
    }

    /**
     * The real stochastic world: after each movement step, each surviving candidate station fails
     * with probability {@code outageProb}, until at most {@code maxDestroyed} have failed.
     */
    public static World stochastic(Collection<Integer> candidates, double outageProb,
                                   int maxDestroyed, long seed) {
        return new World(Set.of(), candidates, outageProb, maxDestroyed, new Random(seed), null);
    }

    /** A scripted world: {@code strikes.get(i)} fails on the (i+1)-th movement step. Deterministic. */
    public static World scripted(List<Set<Integer>> strikes) {
        return new World(Set.of(), List.of(), 0.0, Integer.MAX_VALUE, null, new ArrayDeque<>(strikes));
    }

    /** The stations that are currently offline. This is all the agent gets to observe. */
    public Set<Integer> offline() {
        return destroyed();
    }

    /** @deprecated Prefer {@link #offline()}; kept for existing call sites. */
    @Deprecated
    public Set<Integer> destroyed() {
        return Collections.unmodifiableSet(new HashSet<>(destroyed));
    }

    /** Diagnostics from the most recent {@link #tick()} (empty before any tick). */
    public List<TickRoll> lastTickRolls() {
        return lastTickRolls;
    }

    public double outageProb() { return outageProb; }

    public int maxDestroyed() { return maxDestroyed; }

    /** Advance the world by one movement step, possibly taking more stations offline. */
    public void tick() {
        List<TickRoll> rolls = new ArrayList<>();
        if (schedule != null) {                       // scripted
            Set<Integer> wave = schedule.isEmpty() ? Set.of() : schedule.pollFirst();
            for (int id : wave) {
                boolean neu = destroyed.add(id);
                rolls.add(new TickRoll(id, Double.NaN, neu,
                        neu ? "scripted FAIL this tick" : "already offline"));
            }
            lastTickRolls = List.copyOf(rolls);
            return;
        }
        if (rng == null) {                            // fixed: nothing changes
            lastTickRolls = List.of();
            return;
        }
        for (int id : candidates) {                   // stochastic
            if (destroyed.size() >= maxDestroyed) {
                rolls.add(new TickRoll(id, Double.NaN, false,
                        "skipped (already at G=" + maxDestroyed + ")"));
                continue;
            }
            if (destroyed.contains(id)) {
                rolls.add(new TickRoll(id, Double.NaN, false, "already offline"));
                continue;
            }
            double r = rng.nextDouble();
            boolean fail = r < outageProb;
            if (fail) destroyed.add(id);
            rolls.add(new TickRoll(id, r, fail,
                    fail ? ("roll=" + round3(r) + " < p=" + outageProb + " -> BLOWN")
                         : ("roll=" + round3(r) + " >= p=" + outageProb + " -> survives")));
        }
        lastTickRolls = List.copyOf(rolls);
    }

    private static String round3(double r) {
        return String.format(Locale.US, "%.3f", r);
    }
}
