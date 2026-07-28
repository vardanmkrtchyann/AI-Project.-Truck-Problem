# Truck Refueling Problem

**Course project (AI)** — find the cheapest way for a truck to fill its tank on a road network,
using **informed A\* search** and **online replanning** in a **stochastic environment** where
stations can go offline mid-mission (using the algorithms we learnt throughout the course).

---

## What this project does

A supply truck starts with some fuel and a spending budget. It must **fill its single fuel tank** as
cheaply as possible by driving between stations that sell fuel at different prices.

The twist: the environment is **dynamic and uncertain**. After every movement step, any station can
be knocked **offline** (think: a disaster/outage takes a fuel depot out of service). An offline
station cannot sell fuel, but roads still work — the truck may drive through it as a waypoint to
reach another working station. The truck cannot predict these outages; it can only observe them and
react.

The program:

1. **Plans** an optimal sequence of drives and fuel purchases with **A\*** (`f = g + h`), assuming
   the stations it currently knows about stay online
2. **Executes** the plan one step at a time
3. **Senses** outages after each move and **replans** with A\* if an outage broke the plan
4. **Logs** each decision in plain English (what was done and why)

---

## Problem rules

| Rule | Detail |
|------|--------|
| **One fuel tank** | The engine burns from the same tank we are trying to fill |
| **Goal** | `fuel ≥ tank capacity` and `budget ≥ 0` (location does not matter) |
| **Actions** | `driveTo(station)` — free in $, burns fuel · `buyFuel(k)` — costs `k × price`, only at an **online** station |
| **Stochastic outages** | After each movement step, each surviving station fails with probability `p`, up to `G` total failures |
| **Offline stations** | Cannot refuel there; driving through as a waypoint is still allowed |
| **Budget** | Purchases cannot spend more than the remaining budget |
| **Failure** | The mission fails if the truck strands (no affordable/reachable way to fill) |

### Demo map

```
                 5 km            5 km
   Start ───────────────── A ($3) ───────────────── B ($1)   ← cheapest
                            \                        /
                        5 km \                      / 5 km
                             \                     /
                              ──────── C ($2) ─────

   Start sells no fuel · A is the only exit from Start
   B and C are linked, so the truck can reroute when a station fails
   Tank capacity = 30 L · Start fuel = 20 L · Burn rate = 1 L / km
```

---

## Approach

### Informed A\* search

We treat a single planning pass as a **least-cost search** over truck states:

```
State = (location, fuel, budget left, stations known offline)
```

- **`g(n)`** — dollars already spent to reach this state
- **`h(n)`** — optimistic estimate of dollars still needed
- **`f(n) = g(n) + h(n)`** — estimated total cost of a solution through this state

A\* always expands the state with the smallest `f`. With an **admissible** heuristic (one that never
overestimates), the first goal it finds is **optimal** for the world it currently believes in.

**Heuristic used (min-price):**

```
h = (liters still needed to fill the tank) × (cheapest price among online selling stations)
```

Driving only burns fuel, so you never need *fewer* purchased liters than that gap. No liter can cost
less than the cheapest online price. So `h` is a valid lower bound.

### Online replanning in a stochastic world

A single A\* plan is optimal only for a fixed set of online stations — but outages change that set as
the truck drives. So the agent runs a **plan → act → observe → replan** loop:

1. Plan with A\* over the currently-known online stations
2. Drive one step; the world **ticks**, possibly taking more stations offline
3. **Observe** the new set of offline stations
4. If an outage broke the remaining plan → **run A\* again** from where the truck now stands
5. Repeat until the tank is full, or report failure if no affordable/reachable plan remains

This is the standard "assume the current world, replan when reality changes" strategy (the same idea
behind D\*-style replanning). It reacts to outcomes as they happen instead of reasoning about
probabilities up front.

---

## Design patterns

| Pattern | Role in this project |
|---------|----------------------|
| **Command** | Each move is an `Action` object (`DriveAction`, `BuyFuelAction`) with `isValid`, `cost`, `apply`, `explain` |
| **Strategy** | Pluggable `Heuristic` — currently `MinPriceHeuristic` |
| **Immutable state** | Java `record` `State` with transition methods (`drive`, `buy`, `withClosed`) |
| **Builder / Factory** | `TruckConfig.Builder` and `Scenarios` for clean setup; `World.fixed/stochastic/scripted` factories |
| **Observer** | `DecisionLogger` / `ConsoleLogger` explain every expansion, executed step, and outage |

---

## Project structure

```
truck-refueling-problem/
├── pom.xml
├── README.md
└── src/
    ├── main/java/com/cs246/convoy/
    │   ├── model/      Station, RoadNetwork, TruckConfig, State
    │   ├── action/     Action, DriveAction, BuyFuelAction
    │   ├── search/     Heuristic, MinPriceHeuristic, AStarPlanner
    │   ├── agent/      World (stochastic environment), OnlineReplanningAgent
    │   ├── log/        DecisionLogger, ConsoleLogger
    │   ├── scenario/   Scenarios (demo map + truck config)
    │   └── app/        Main (presentation demo)
    └── test/java/com/cs246/convoy/
        └── ConvoyTest.java
```

---

## How to run

**Requirements:** JDK 17+ (Maven optional)

### With Maven

```bash
mvn test          # run unit tests
mvn exec:java     # run the presentation demo
```

### Without Maven (PowerShell)

```powershell
$jdk = "C:\Users\varda\.jdks\ms-17.0.19\bin"   # adjust path if needed
$srcs = (Get-ChildItem -Recurse src\main\java -Filter *.java).FullName
& "$jdk\javac.exe" -d out $srcs
& "$jdk\java.exe" -cp out com.cs246.convoy.app.Main
```

---

## Demo scenarios (what you will see)

| Scene | Setup | Expected result |
|-------|--------|-----------------|
| **1 — Optimal plan** | Budget $65, all stations online | Drive Start → A → B, buy 20 L at B → **$20** |
| **2 — Mid-mission outage** | Budget $65, **B fails after the first move** | Committed to A; B fails; replans and fills at C → **$40** (1 replan) |
| **3 — Stochastic world** | Budget $100, `p = 0.4`, up to 2 outages | Same map, replayed over several random seeds; cost and replans vary with luck |
| **4 — Infeasible** | Budget $15 | No plan — cheapest fill costs **$20** |

Unit tests in `ConvoyTest` lock in the deterministic cases and check invariants across many random
seeds (every success ends with a full tank and never overspends the budget).

---

## Repository

[github.com/vardanmkrtchyann/AI-Project.-Truck-Problem](https://github.com/vardanmkrtchyann/AI-Project.-Truck-Problem)
