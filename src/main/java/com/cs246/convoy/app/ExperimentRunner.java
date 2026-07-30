package com.cs246.convoy.app;

import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Environments;
import com.cs246.convoy.scenario.Environments.Env;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Batch experiments used for the project report.
 * Run: {@code java com.cs246.convoy.app.ExperimentRunner}
 */
public final class ExperimentRunner {

    private static final int N = 200;
    private static final double[] PS = {0.0, 0.2, 0.4, 0.6, 0.8};

    public static void main(String[] args) {
        System.out.println("=== Deterministic baselines per environment ===");
        System.out.println("env,optimal_cost,success_all_open,spent_all_open");
        for (Env env : Environments.all()) {
            int opt = optimalCost(env);
            var r = runFixed(env, Set.of());
            System.out.printf(Locale.US, "%s,%d,%s,%d%n",
                    env.id(), opt, r.success(), r.spent());
        }

        System.out.println();
        System.out.println("=== Stochastic sweep (N=" + N + ") ===");
        System.out.println("env,p,G,success_rate,mean_spent_all,sd_spent_all,mean_replans_all,sd_replans_all,mean_offline_all,mean_actions_all");
        for (Env env : Environments.all()) {
            for (double p : PS) {
                Stats s = sweep(env, p, env.maxOutages(), N);
                System.out.printf(Locale.US,
                        "%s,%.1f,%d,%.4f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                        env.id(), p, env.maxOutages(), s.successRate,
                        s.meanSpent, s.sdSpent, s.meanReplans, s.sdReplans,
                        s.meanOffline, s.meanActions);
            }
        }

        System.out.println();
        System.out.println("=== Budget stress on E1-triangle at p=0.4, G=2 ===");
        System.out.println("budget,success_rate,mean_spent_all,sd_spent_all,mean_replans_all");
        Env base = Environments.triangle();
        for (int budget : List.of(25, 35, 45, 65, 100)) {
            Env stressed = withBudget(base, budget);
            Stats s = sweep(stressed, 0.4, 2, N);
            System.out.printf(Locale.US, "%d,%.4f,%.2f,%.2f,%.2f%n",
                    budget, s.successRate, s.meanSpent, s.sdSpent, s.meanReplans);
        }

        System.out.println();
        System.out.println("=== Outage-cap G sweep on E3-star at p=0.5 ===");
        System.out.println("G,success_rate,mean_spent_all,sd_spent_all,mean_replans_all,mean_offline_all");
        Env star = Environments.star();
        for (int G : List.of(0, 1, 2, 3, 4)) {
            Stats s = sweep(star, 0.5, G, N);
            System.out.printf(Locale.US, "%d,%.4f,%.2f,%.2f,%.2f,%.2f%n",
                    G, s.successRate, s.meanSpent, s.sdSpent, s.meanReplans, s.meanOffline);
        }
    }

    private static Env withBudget(Env env, int budget) {
        TruckConfig cfg = new TruckConfig.Builder()
                .tankCapacity(env.config().tankCapacity())
                .startFuel(env.config().startFuel())
                .kmPerLiter(1)
                .fuelStep(1)
                .budget(budget)
                .build();
        return new Env(env.id(), env.title(), env.description(),
                env.network(), env.failable(), cfg, env.maxOutages());
    }

    private static int optimalCost(Env env) {
        State start = new State(env.network().startId(), env.config().startFuel(),
                env.config().budget(), Set.of());
        var plan = new AStarPlanner().plan(start, env.network(), env.config(),
                new MinPriceHeuristic(), DecisionLogger.SILENT);
        if (plan == null) return -1;
        return AStarPlanner.cost(plan, start, env.network(), env.config());
    }

    private static OnlineReplanningAgent.Result runFixed(Env env, Set<Integer> offline) {
        return new OnlineReplanningAgent().run(
                World.fixed(offline), env.network(), env.config(),
                new MinPriceHeuristic(), DecisionLogger.SILENT);
    }

    private static Stats sweep(Env env, double p, int G, int n) {
        int succ = 0;
        List<Double> spent = new ArrayList<>();
        List<Double> replans = new ArrayList<>();
        List<Double> offline = new ArrayList<>();
        List<Double> actions = new ArrayList<>();
        for (long seed = 0; seed < n; seed++) {
            World world = World.stochastic(env.failable(), p, G, seed);
            var r = new OnlineReplanningAgent().run(
                    world, env.network(), env.config(),
                    new MinPriceHeuristic(), DecisionLogger.SILENT);
            if (r.success()) succ++;
            spent.add((double) r.spent());
            replans.add((double) r.replans());
            offline.add((double) r.finalState().closed().size());
            actions.add((double) r.executed().size());
        }
        return new Stats(succ / (double) n, mean(spent), std(spent),
                mean(replans), std(replans), mean(offline), mean(actions));
    }

    private record Stats(double successRate, double meanSpent, double sdSpent,
                         double meanReplans, double sdReplans,
                         double meanOffline, double meanActions) { }

    private static double mean(List<Double> xs) {
        if (xs.isEmpty()) return 0;
        double s = 0;
        for (double x : xs) s += x;
        return s / xs.size();
    }

    private static double std(List<Double> xs) {
        if (xs.size() < 2) return 0;
        double m = mean(xs), s = 0;
        for (double x : xs) s += (x - m) * (x - m);
        return Math.sqrt(s / (xs.size() - 1));
    }
}
