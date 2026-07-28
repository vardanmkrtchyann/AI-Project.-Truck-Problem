# Truck Refueling Problem

**Course project (AI)** — find the cheapest way for a truck to fill its tank on a road network,
using **informed A\* search** and **online replanning** when a station turns out to be closed.

> Deterministic least-cost search. **No MDP. No value iteration.**

---

## What this project does

A supply truck starts with some fuel and a spending budget. It must **fill its single fuel tank** as
cheaply as possible by driving between stations that sell fuel at different prices.

The program:

1. **Plans** an optimal sequence of drives and fuel purchases with **A\*** (`f = g + h`)
2. **Executes** that plan step by step
3. **Replans** if it discovers a station is closed (buying is blocked there, but the road still works)
4. **Logs** each decision in plain English (what was done and why)

---

## Problem rules

| Rule | Detail |
|------|--------|
| **One fuel tank** | The engine burns from the same tank we are trying to fill |
| **Goal** | `fuel ≥ tank capacity` and `budget ≥ 0` (location does not matter) |
| **Actions** | `driveTo(station)` — free in $, burns fuel · `buyFuel(k)` — costs `k × price`, only at an **open** station |
| **Closed stations** | Still valid to drive to / through; buying is disabled |
| **Budget** | Purchases cannot spend more than the remaining budget |

### Demo map

```
              5 km           5 km
   Start ──────────── A ──────────── B  ($1 / L)   ← cheapest
                      │
                      │ 5 km
                      │
                      C  ($2 / L)

   A = $3 / L · Start sells no fuel
   Tank capacity = 30 L · Start fuel = 20 L · Burn rate = 1 L / km
```

---

## Approach

### Informed A\* search

We treat the problem as a **least-cost search** over truck states:

```
State = (location, fuel, budget left, known closed stations)
```

- **`g(n)`** — dollars already spent to reach this state
- **`h(n)`** — optimistic estimate of dollars still needed
- **`f(n) = g(n) + h(n)`** — estimated total cost of a solution through this state

A\* always expands the state with the smallest `f`. With an **admissible** heuristic (one that never
overestimates), the first goal it finds is **optimal**.

**Heuristic used (min-price):**

```
h = (liters still needed to fill the tank) × (cheapest price among open selling stations)
```

Driving only burns fuel, so you never need *fewer* purchased liters than that gap. No liter can cost
less than the cheapest open price. So `h` is a valid lower bound.

### Online replanning

The planner does not always know which stations are closed in the real world.

1. Plan assuming stations are open (unless already known closed)
2. Drive; **sense** the true status on arrival
3. If a planned buy becomes illegal → update belief → **run A\* again** from the current state
4. Repeat until the tank is full or no affordable plan remains

---

## Design patterns

| Pattern | Role in this project |
|---------|----------------------|
| **Command** | Each move is an `Action` object (`DriveAction`, `BuyFuelAction`) with `isValid`, `cost`, `apply`, `explain` |
| **Strategy** | Pluggable `Heuristic` — currently `MinPriceHeuristic` |
| **Immutable state** | Java `record` `State` with transition methods (`drive`, `buy`) |
| **Builder / Factory** | `TruckConfig.Builder` and `Scenarios` for clean setup |
| **Observer** | `DecisionLogger` / `ConsoleLogger` explain every expansion and executed step |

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
    │   ├── agent/      OnlineReplanningAgent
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
| **1 — Optimal plan** | Budget $65, all stations open | Drive Start → A → B, buy 20 L at B → **$20** |
| **2 — Replanning** | Budget $65, **B secretly closed** | Plan aimed at B; on arrival senses CLOSED; replans; fills at C → **$60** (1 replan) |
| **3 — Infeasible** | Budget $15 | No plan — cheapest fill costs **$20** |

Unit tests in `ConvoyTest` lock in these results.

---

## Why not MDP / value iteration?

The world is **deterministic**: each action has one outcome. Closed stations are fixed facts the agent
learns by visiting them. That is a **planning + replanning** problem, solved cleanly with A\*, not
with probabilities, Bellman backups, or value tables.

---

## Repository

[github.com/vardanmkrtchyann/AI-Project.-Truck-Problem](https://github.com/vardanmkrtchyann/AI-Project.-Truck-Problem)
