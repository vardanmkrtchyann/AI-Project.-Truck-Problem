package com.cs246.convoy.agent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The (stochastic) environment the truck lives in.
 *
 * <p>Stations can go <em>offline</em> during a mission (think: a disaster/outage takes a fuel depot
 * out of service). The world is dynamic and uncertain: after every movement step the agent takes,
 * each still-standing station has an independent probability of failing, up to a maximum of
 * {@code G} total failures. A station that goes offline stays offline, and its path cost becomes
 * effectively infinite: the truck can neither refuel there nor route through it.</p>
 *
 * <p>The agent does not know the future. It can only observe the current set of offline stations
 * (via {@link #destroyed()}) and replan when its plan breaks. Three flavours are provided:</p>
 * <ul>
 *   <li>{@link #fixed(Set)} &ndash; a deterministic world (no new outages), for a clean baseline.</li>
 *   <li>{@link #stochastic(Collection, double, int, long)} &ndash; the real, random environment.</li>
 *   <li>{@link #scripted(List)} &ndash; a fixed schedule of outages, for reproducible demos/tests.</li>
 * </ul>
 */
public final class World {

    private final Set<Integer> destroyed = new HashSet<>();
    private final List<Integer> candidates;      // stations that may fail
    private final double outageProb;             // per-station probability, per movement step
    private final int maxDestroyed;              // G: cap on total failures
    private final Random rng;                     // null unless stochastic
    private final Deque<Set<Integer>> schedule;   // null unless scripted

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
    public Set<Integer> destroyed() {
        return Collections.unmodifiableSet(new HashSet<>(destroyed));
    }

    /** Advance the world by one movement step, possibly taking more stations offline. */
    public void tick() {
        if (schedule != null) {                       // scripted
            if (!schedule.isEmpty()) destroyed.addAll(schedule.pollFirst());
            return;
        }
        if (rng == null) return;                      // fixed: nothing changes
        for (int id : candidates) {                   // stochastic
            if (destroyed.size() >= maxDestroyed) break;
            if (destroyed.contains(id)) continue;
            if (rng.nextDouble() < outageProb) destroyed.add(id);
        }
    }
}
