# Truck Refueling Problem — Team Guide

**Read this first if you need to present or defend the project.**  
This document explains *what we built and why*, in the style of AIMA (Russell & Norvig): environment, problem formulation, examples, then how the pieces map to code. You do **not** need to be a Java expert. If you know Python, treat Java classes like Python classes, and `record` / immutable objects like frozen dataclasses or named tuples.

> **One-sentence pitch:** We fill a truck’s fuel tank at minimum dollar cost using **informed A\*** search, while a **stochastic** environment may take gas stations offline after each drive; when that breaks the plan, the agent **replans** with A\* again. No MDP. No value iteration.

---

## 1. The story (neutral framing)

Imagine a small road network of fuel stations with different prices. A truck must **fill its tank completely** as cheaply as possible. Fuel is also burned while driving, so every kilometer makes the tank *harder* to fill (you must buy more later).

The world is uncertain: after the truck moves, stations can randomly go **offline** (outage / disaster). An offline station **cannot sell fuel**, but the roads still work — the truck may still **drive through** it as a waypoint to reach another station.

The truck does not magically know the future. It plans for the world it currently believes, acts, observes new outages, and replans if needed.

---

## 2. Environment (AIMA-style)

### 2.1 PEAS description

| Element | Our problem |
|--------|-------------|
| **Performance** | Minimize dollars spent to fill the tank; stay within budget; succeed if possible |
| **Environment** | Road network of stations with prices; stochastic outages after movement |
| **Actuators** | Drive to a neighbor; buy fuel at the current station |
| **Sensors** | After each drive, observe which stations are currently offline |

### 2.2 Environment properties

| Property | Classification | Why |
|----------|----------------|-----|
| Fully / partially observable | **Partially observable about the future**; **observable about current outages** after each move | The agent sees today’s offline set, but not which stations will fail next |
| Deterministic / stochastic | **Stochastic** | After a drive, each surviving station fails with probability \(p\), up to at most \(G\) total failures |
| Episodic / sequential | **Sequential** | Earlier drives burn fuel and change which plans remain affordable |
| Static / dynamic | **Dynamic** | The world can change while the agent is executing a plan |
| Discrete / continuous | **Discrete** | Stations, integer liters, integer dollars |
| Single / multi-agent | **Single-agent** | Only our truck plans |

### 2.3 The demo map

```
                 5 km            5 km
   Start ───────────────── A ($3/L) ───────────────── B ($1/L)   ← cheapest
                            \                          /
                        5 km \                        / 5 km
                             \                       /
                              ──────── C ($2/L) ─────
```

Typical demo numbers:

| Parameter | Value | Meaning |
|-----------|-------|---------|
| Tank capacity | 30 L | Goal: fuel ≥ 30 |
| Start fuel | 20 L | Enough to move a bit |
| Burn rate | 1 L / km | A 5 km drive burns 5 L |
| Budget (happy path) | $65 or $100 | Must not overspend |
| Outage probability \(p\) | 0.4 | Per station, after each drive |
| Max outages \(G\) | 2 | Cap on how many can fail |

**Start** sells no fuel. **A**, **B**, **C** sell at $3, $1, $2 per liter.

---

## 3. Problem formulation (search problem)

AIMA defines a search problem by: **state space, initial state, actions, transition model, goal test, path cost.**

### 3.1 State

A state is everything the planner needs to decide what to do next:

\[
\text{State} = (\text{location},\; \text{fuel},\; \text{budgetLeft},\; \text{offlineStations})
\]

Example at the beginning:

```
(location=Start, fuel=20, budgetLeft=65, offline=∅)
```

After driving Start → A (5 km):

```
(location=A, fuel=15, budgetLeft=65, offline=∅)
```

**Python mental model:**

```python
# like a frozen dataclass / namedtuple
State = (location, fuel, budget_left, frozenset(offline_ids))
```

Important: states are **immutable**. An action does not “edit” a state; it returns a **new** state. That makes search safe (no accidental shared mutation) and lets A\* detect “I’ve seen this situation before.”

### 3.2 Initial state

Truck at Start, with configured start fuel and full budget, knowing whatever stations are already offline (usually none).

### 3.3 Actions

Only two kinds of actions:

| Action | Effect | Dollar cost |
|--------|--------|-------------|
| `driveTo(X)` | Move to neighbor X; burn fuel for distance | **$0** |
| `buyFuel(k)` | Add \(k\) liters at current station; pay \(k \times\) price | **\(k \times\) price** |

Rules of thumb:

- You can only drive to a **neighbor** on the map, and only if you have enough fuel for the trip.
- You can only buy if the current station **sells fuel** and is **not offline**.
- You cannot overfill the tank.
- You cannot spend more than `budgetLeft`.

### 3.4 Transition model

Deterministic *given the current offline set*:

- Drive: new location, less fuel, same budget, same offline set.
- Buy: same location, more fuel, less budget, same offline set.

Outages are **not** chosen inside A\*. They happen in the **real world** after a drive (see §6). While planning, A\* assumes the offline set stays as currently known.

### 3.5 Goal test

\[
\text{goal}(s) \iff s.\text{fuel} \ge \text{tankCapacity} \;\land\; s.\text{budgetLeft} \ge 0
\]

Location does **not** matter. Filling the tank anywhere counts as success.

### 3.6 Path cost

Path cost = **total dollars spent** (sum of buy costs). Driving is free in money but costly in fuel.

We want a **minimum-cost** plan (cheapest fill), not merely any plan.

---

## 4. Informed search: A\* and \(f = g + h\)

### 4.1 What A\* is doing (intuition)

Think of A\* as exploring possible futures of the truck:

> “If I buy here… or drive there… which unfinished situation looks cheapest overall?”

For every candidate state \(n\):

\[
f(n) = g(n) + h(n)
\]

| Symbol | Meaning in our project |
|--------|-------------------------|
| \(g(n)\) | Dollars **already spent** to reach \(n\) |
| \(h(n)\) | Optimistic estimate of dollars **still needed** |
| \(f(n)\) | Estimated **total** cost of a solution through \(n\) |

A\* always expands the state with the smallest \(f\).  
If \(h\) is **admissible** (never overestimates), the first goal A\* removes from the frontier is **optimal**.

### 4.2 Our heuristic \(h\) (min-price)

\[
h(s) = (\text{tankCapacity} - s.\text{fuel}) \times (\text{cheapest price among online selling stations})
\]

Why this is admissible:

1. To finish, you must buy **at least** `capacity − fuel` more liters. Driving only burns fuel, so it never reduces how many liters you must eventually buy.
2. No purchased liter can cost **less** than the cheapest currently online price.
3. Therefore \(h\) is a **lower bound** on remaining dollar cost — it never overestimates.

**Worked example**

Tank = 30 L, fuel = 20 L, B=$1 online → need 10 L:

\[
h = 10 \times 1 = \$10
\]

If B is offline and C=$2 is the cheapest remaining:

\[
h = 10 \times 2 = \$20
\]

If the tank is already full: \(h = 0\).

### 4.3 Worked plan (all stations online)

Start: fuel 20, budget 65.

A natural optimal plan:

1. `driveTo(A)` — burn 5 L → fuel 15  
2. `driveTo(B)` — burn 5 L → fuel 10  
3. `buyFuel(20)` at B ($1/L) → fuel 30, cost **$20**

Why not fill at A? A is $3/L. Filling ~15 L there would cost about $45 — worse.  
Why not fill at C? C is $2/L → about $40 for 20 L after the same travel — still worse than B.

So the cheapest fill is **$20 at B**.

### 4.4 What A\* expands (conceptual, not every node)

At Start, only useful action: drive to A.  
At A, A\* considers buying at $3 *or* driving toward B/C.  
Because \(h\) says cheap liters exist at B, routes toward B look better on \(f\).  
When A\* first reaches a state with fuel ≥ 30, that path is the cheapest under current beliefs.

**Python analogy for the frontier:**

```python
# priority queue ordered by f = g + h
frontier = PriorityQueue()  # smallest f first
frontier.put((f, state, g, path))
```

Java’s `PriorityQueue` + our `Node` record play the same role.

---

## 5. Stochastic outages (the uncertain world)

### 5.1 How randomness works

After **every drive** (a movement step), the world “ticks”:

- Each station that can still fail is considered independently.
- With probability \(p\) it becomes offline.
- At most \(G\) stations may be offline in total.
- Offline stations stay offline for the rest of the mission.
- Offline ⇒ **cannot buy** there.
- Offline ⇒ **can still drive through** (roads remain).

Which stations can fail on the demo map? A, B, C (Start has no depot).

### 5.2 Three world modes (for demos and tests)

| Mode | Behavior | Use |
|------|----------|-----|
| **Stochastic** | Random outages with seed \(p, G\) | Real uncertain environment |
| **Scripted** | Fixed schedule (“after move 1, B fails”) | Reproducible presentation |
| **Fixed** | No new outages (maybe some already offline) | Baseline / unit tests |

### 5.3 Important conceptual split

| Layer | Question it answers |
|-------|---------------------|
| **A\*** | “Given what I know *right now*, what’s the cheapest plan?” |
| **World** | “After this drive, did anything go offline?” |
| **Agent** | “Did that break my plan? If yes, call A\* again from here.” |

We do **not** compute expected values over all future outage combinations (that would be MDP-style). We **react** when reality changes.

---

## 6. Online replanning agent (plan → act → observe → replan)

This is the outer loop that runs a full mission.

```
observe current offline stations
plan = A*(current state)
while tank not full:
    if next action missing or illegal:
        plan = A*(current state) again   # REPLAN
        if no plan: FAIL
    execute next action
    if action was a DRIVE:
        world.tick()                     # possible outages
        update known offline set
        if remaining plan no longer valid:
            discard plan                 # force replan next loop
SUCCESS
```

### 6.1 Presentation example (scripted)

Budget $65. First plan aims at cheap B ($20).

1. Plan: Start → A → B, buy 20 L  
2. Execute: drive Start → A  
3. Outage: **B goes offline**  
4. Planned `buyFuel` at B is now illegal → **replan**  
5. New plan from A: drive to C, buy 20 L at $2 → **$40**  
6. Success, with 1 replan

What the team should say out loud:

> “A\* gave an optimal plan for the world we believed. Reality changed. We did not restart the mission from scratch with an MDP; we ran A\* again from the truck’s current position.”

---

## 7. Design patterns (short, grade-friendly)

| Pattern | Where | What to say |
|---------|-------|-------------|
| **Command** | `Action`, `DriveAction`, `BuyFuelAction` | Each move is an object that knows how to check legality, cost itself, apply itself, and explain itself |
| **Strategy** | `Heuristic`, `MinPriceHeuristic` | A\* asks “estimate remaining cost?” without hard-coding one formula; we could swap heuristics |
| **Immutable state** | `State` (Java `record`) | Transitions return new states; equality/hashing work for A\* closed set |
| **Builder / Factory** | `TruckConfig.Builder`, `Scenarios`, `World.fixed/stochastic/scripted` | Clean construction of configs, maps, environments |
| **Observer** | `DecisionLogger`, `ConsoleLogger` | Planner/agent emit events; logger prints reasoning for the demo |

Why Command matters (even for a Python person):

> Without action objects, A\* would be full of `if action == "buy": ... elif action == "drive": ...`. With actions, the planner just says “for each legal action, apply it.” Logging also becomes natural: each action can explain *why* it was taken.

---

## 8. Project map: packages and classes

Think of packages as folders of related ideas.

```
com.cs246.convoy/
├── model/      what the world looks like (static facts + truck state)
├── action/     what the truck can do
├── search/     A* planner + heuristic
├── agent/      stochastic World + online replanning loop
├── log/        printable explanations
├── scenario/   demo map factory
└── app/        Main demo for presentation
```

### 8.1 `model` — the facts

| Class | Role | Python analogy |
|-------|------|----------------|
| `Station` | One map node: id, name, sells?, price | `dict` or small class |
| `RoadNetwork` | Graph: stations + undirected edges with km | `networkx` graph / adjacency dict |
| `TruckConfig` | Tank size, start fuel, burn rate, budget, fuel step | config object / dataclass |
| `State` | Search state snapshot | frozen dataclass |

### 8.2 `action` — the verbs

| Class | Role |
|-------|------|
| `Action` | Interface: `isValid`, `cost`, `apply`, `describe`, `explain` |
| `DriveAction` | Drive to neighbor; dollar cost 0; burns fuel |
| `BuyFuelAction` | Buy \(k\) liters; blocked if station does not sell / is offline / overfill / overspend |

### 8.3 `search` — the planner

| Class | Role |
|-------|------|
| `Heuristic` | Strategy interface for \(h(s)\) |
| `MinPriceHeuristic` | \(h = \text{need} \times \text{min online price}\) |
| `AStarPlanner` | Informed least-cost search; returns list of actions or `null` / failure |

### 8.4 `agent` — execution in uncertainty

| Class | Role |
|-------|------|
| `World` | Stochastic / scripted / fixed outage environment; `tick()` after drives |
| `OnlineReplanningAgent` | Mission loop: plan, act, observe, replan |

### 8.5 `log`, `scenario`, `app`

| Class | Role |
|-------|------|
| `DecisionLogger` | Observer interface (silent by default) |
| `ConsoleLogger` | Prints `[PLAN]`, `[DO]`, `[OUTAGE]`, `[REPLAN]` |
| `Scenarios` | Builds the demo network + truck config |
| `Main` | Presentation scenes |
| `ConvoyTest` | Automated checks that key behaviors stay true |

---

## 9. Java ↔ Python cheat sheet (for the non-Java teammate)

| Java idea | Rough Python idea |
|-----------|-------------------|
| `class` / `final class` | `class` (final ≈ “please don’t subclass”) |
| `interface` | Protocol / ABC / duck typing |
| `record State(...)` | `@dataclass(frozen=True)` |
| `new DriveAction(2)` | `DriveAction(2)` |
| `List<Action>` | `list[Action]` |
| `Set<Integer>` | `set[int]` |
| `null` | `None` |
| `PriorityQueue` | `heapq` / `queue.PriorityQueue` |
| Packages (`com.cs246...`) | Modules / folders |
| `implements Action` | “this object provides the Action methods” |

You can understand the whole project by reading **ideas**, not Java syntax.

---

## 10. What each demo scene proves

| Scene | Setup | Takeaway for grades |
|-------|--------|---------------------|
| 1 Optimal plan | All online, budget $65 | A\* finds cheapest fill: **$20 at B** |
| 2 Mid-mission outage | B fails after first drive | Online replanning works; fill at C for **$40** |
| 3 Stochastic seeds | \(p=0.4\), \(G=2\) | Same map, different luck → different cost/replans |
| 4 Infeasible | Budget $15 | Honest failure: cheapest fill needs $20 |

---

## 11. Common oral-exam / presentation questions

**Q: Is the environment stochastic?**  
Yes. After each drive, stations may go offline with probability \(p\) (capped by \(G\)).

**Q: Then why not use an MDP / value iteration?**  
Because we are not computing an optimal *policy* over the full probability tree of future outages. We use **deterministic A\*** for the current belief, then **replan** when observed outages invalidate the plan. That is a standard online-planning approach: react to observations instead of enumerating all futures.

**Q: What is \(g\), \(h\), \(f\)?**  
\(g\) = money already spent; \(h\) = optimistic remaining money; \(f = g + h\). Expand smallest \(f\).

**Q: Is the heuristic admissible? Why does that matter?**  
Yes: needed liters × cheapest online price never overestimates. Admissibility ⇒ first goal A\* finds is optimal for the current offline set.

**Q: Can the truck visit a broken station?**  
Yes (current rule). It may drive through as a waypoint. It may **not** buy there.

**Q: What happens if the cheap station dies mid-trip?**  
The current buy action becomes illegal; the agent discards the broken plan and runs A\* again from its current location.

**Q: Where is probability written in code?**  
In `World` as `outageProb`. The demo currently passes `0.4` when creating `World.stochastic(...)`.

**Q: What design patterns did you use?**  
Command (actions), Strategy (heuristic), immutable state, Builder/Factory, Observer (logger).

---

## 12. Suggested reading order for teammates

1. This document (§1–§6) — understand the problem without code  
2. `Scenarios.java` — see the map numbers  
3. `State.java` — the search state  
4. `DriveAction` / `BuyFuelAction` — the two verbs  
5. `MinPriceHeuristic` — how \(h\) is computed  
6. `AStarPlanner` — the search loop  
7. `World` — randomness  
8. `OnlineReplanningAgent` — the mission loop  
9. `Main` — run the demo and match console output to the story  

---

## 13. Glossary

| Term | Meaning |
|------|---------|
| **Admissible heuristic** | Never overestimates true remaining cost |
| **Frontier / open set** | States waiting to be expanded |
| **Closed set** | States already expanded |
| **Online replanning** | Recompute a plan during execution when the world changes |
| **Offline station** | Cannot sell fuel; still reachable by driving |
| **Fuel step** | Buy amounts are multiples of this (e.g. 1 L) |
| **Seed** | Number that makes “random” runs reproducible |

---

## 14. Bottom line for full grades

If every teammate can say these five sentences clearly, you are in good shape:

1. **Problem:** fill one tank at minimum dollar cost on a priced road network.  
2. **Search:** informed A\* with \(f = g + h\), where \(h\) = needed liters × cheapest online price.  
3. **Uncertainty:** after each drive, stations may go offline randomly (stochastic environment).  
4. **Response:** observe outages; if the plan breaks, replan with A\* from the current state.  
5. **Not an MDP:** we do not solve Bellman equations; we use search + reactive replanning, with clear logging of every decision.

---

*Project repo:* [AI-Project.-Truck-Problem](https://github.com/vardanmkrtchyann/AI-Project.-Truck-Problem)  
*Branch with this design:* `stochastic`
