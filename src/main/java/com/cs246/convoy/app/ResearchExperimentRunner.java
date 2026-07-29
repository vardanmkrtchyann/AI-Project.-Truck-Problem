package com.cs246.convoy.app;

import com.cs246.convoy.action.Action;
import com.cs246.convoy.agent.FailureReason;
import com.cs246.convoy.agent.OnlineReplanningAgent;
import com.cs246.convoy.agent.World;
import com.cs246.convoy.log.CountingDecisionLogger;
import com.cs246.convoy.log.DecisionLogger;
import com.cs246.convoy.model.State;
import com.cs246.convoy.model.TruckConfig;
import com.cs246.convoy.scenario.Environments;
import com.cs246.convoy.scenario.Environments.Env;
import com.cs246.convoy.search.AStarPlanner;
import com.cs246.convoy.search.MinPriceHeuristic;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reproducible research experiments for the truck-refuelling project.
 *
 * <p>Examples:</p>
 * <pre>
 *   java com.cs246.convoy.app.ResearchExperimentRunner --runs=1000
 *   java com.cs246.convoy.app.ResearchExperimentRunner --study=outage --runs=2000
 *   java com.cs246.convoy.app.ResearchExperimentRunner --study=fuel-step --output=results
 * </pre>
 *
 * <p>Every comparison reuses seeds {@code 0..runs-1}, so two configurations are exposed to
 * reproducible random streams. CSV files are written under the selected output directory.</p>
 */
public final class ResearchExperimentRunner {

    private static final int DEFAULT_RUNS = 200;
    private static final int RELAXED_BUDGET = 1_000_000;

    private static final Set<String> VALID_STUDIES = Set.of(
            "all", "baseline", "environment", "outage", "budget",
            "start-fuel", "capacity", "consumption", "fuel-step"
    );

    private static final List<String> SWEEP_HEADER = List.of(
            "environment", "p", "G", "runs",
            "tank_capacity", "start_fuel", "budget", "fuel_per_km", "fuel_step",
            "all_open_min_cost",
            "success_rate", "success_ci95_low", "success_ci95_high",
            "mean_spent_all", "sd_spent_all",
            "mean_spent_success", "sd_spent_success", "mean_spent_failure",
            "mean_cost_overhead_success", "mean_relative_overhead_success_pct",
            "mean_replans_all", "sd_replans_all", "mean_replans_success",
            "mean_actions_all", "sd_actions_all", "mean_actions_success",
            "mean_offline_all", "sd_offline_all", "mean_offline_success",
            "mean_expanded_states_all", "sd_expanded_states_all",
            "mean_evaluated_actions_all", "sd_evaluated_actions_all",
            "mean_planning_ms_all", "sd_planning_ms_all",
            "fail_no_initial_plan", "fail_no_plan_after_outage"
    );

    private ResearchExperimentRunner() { }

    public static void main(String[] args) throws IOException {
        Locale.setDefault(Locale.US);
        Options options = Options.parse(args);
        if (options.help()) {
            printUsage();
            return;
        }

        Files.createDirectories(options.output());
        System.out.printf("Research experiments: study=%s, runs=%d, output=%s%n",
                options.study(), options.runs(), options.output().toAbsolutePath());
        System.out.println("Each stochastic comparison uses the same seeds: 0.." +
                (options.runs() - 1));

//        if (selected(options, "baseline")) runBaselines(options.output());
//        if (selected(options, "environment")) runEnvironmentComparison(options);
//        if (selected(options, "outage")) runOutageMatrix(options);
        if (selected(options, "budget")) runBudgetStudy(options);
        if (selected(options, "start-fuel")) runStartFuelStudy(options);
//        if (selected(options, "capacity")) runCapacityStudy(options);
//        if (selected(options, "consumption")) runConsumptionStudy(options);
//        if (selected(options, "fuel-step")) runFuelStepStudy(options);

        System.out.println("Finished. CSV files are in: " + options.output().toAbsolutePath());
    }

    private static boolean selected(Options options, String study) {
        return options.study().equals("all") || options.study().equals(study);
    }

    // ---------------------------------------------------------------------------------------------
    // Study 0: deterministic all-open baselines
    // ---------------------------------------------------------------------------------------------

    private static void runBaselines(Path output) throws IOException {
        Path file = output.resolve("00_deterministic_baselines.csv");
        List<String> header = List.of(
                "environment", "success", "optimal_cost", "actions",
                "expanded_states", "evaluated_actions", "planning_ms",
                "tank_capacity", "start_fuel", "budget", "fuel_per_km", "fuel_step"
        );

        try (CsvWriter csv = new CsvWriter(file, header)) {
            for (Env env : Environments.all()) {
                Baseline b = deterministicBaseline(env);
                TruckConfig c = env.config();
                csv.row(env.id(), b.success(), b.cost(), b.actions(),
                        b.expanded(), b.evaluated(), fmt(b.planningMs()),
                        c.tankCapacity(), c.startFuel(), c.budget(), c.fuelFor(1), c.fuelStep());
                System.out.printf("[baseline] %-12s success=%-5s cost=$%-4d expanded=%d%n",
                        env.id(), b.success(), b.cost(), b.expanded());
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 1: compare the supplied network/price environments
    // ---------------------------------------------------------------------------------------------

    private static void runEnvironmentComparison(Options options) throws IOException {
        Path file = options.output().resolve("01_environment_comparison.csv");
        double[] probabilities = {0.0, 0.2, 0.4, 0.6, 0.8};

        try (CsvWriter csv = new CsvWriter(file, SWEEP_HEADER)) {
            for (Env env : Environments.all()) {
                //int g = Math.min(3, env.failable().size());
                int g = 3;
                for (double p : probabilities) {
                    writeSweep(csv, env, p, g, options.runs());
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 2: p x G outage-severity matrix
    // ---------------------------------------------------------------------------------------------

    private static void runOutageMatrix(Options options) throws IOException {
        Path file = options.output().resolve("02_outage_probability_x_cap.csv");
        double[] probabilities = {0.0, 0.2, 0.4, 0.6, 0.8};
        List<Env> environments = Environments.all();

        try (CsvWriter csv = new CsvWriter(file, SWEEP_HEADER)) {
            for (Env env : environments) {
                for (int g = 0; g <= Math.min(3, env.failable().size()); g++) {
                    for (double p : probabilities) {
                        writeSweep(csv, env, p, g, options.runs());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 3: budget relative to the deterministic minimum cost
    // ---------------------------------------------------------------------------------------------

    private static void runBudgetStudy(Options options) throws IOException {
        Path file = options.output().resolve("03_budget_robustness.csv");
        double[] multipliers = {0.75, 1.00, 1.10, 1.25, 1.50, 2.00};
        double[] probabilities = {0.0, 0.2, 0.4, 0.6, 0.8};
        List<Env> environments = Environments.all();

        List<String> header = prepend(SWEEP_HEADER, "budget_multiplier");
        try (CsvWriter csv = new CsvWriter(file, header)) {
            for (Env base : environments) {
                int referenceCost = allOpenMinimumCost(base);
                for (double multiplier : multipliers) {
                    int budget = (int) Math.ceil(referenceCost * multiplier);
                    Env env = withConfig(base, base.config().toBuilder().budget(budget).build());
                    for (double p : probabilities) {
                        SweepStats stats = sweep(env, p, Math.min(2, env.failable().size()),
                                options.runs());
                        csv.rowWithPrefix(fmt(multiplier), sweepCells(env, p,
                                Math.min(2, env.failable().size()), options.runs(), stats));
                        printSweep("budget x" + fmt(multiplier), env, p, stats);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 4: starting-fuel ratio
    // ---------------------------------------------------------------------------------------------

    private static void runStartFuelStudy(Options options) throws IOException {
        Path file = options.output().resolve("04_start_fuel.csv");
        double[] ratios = {0.20, 0.40, 0.50, 0.60, 0.80, 1.00};
        double[] probabilities = {0.0, 0.2, 0.4, 0.6, 0.8};
        List<Env> environments = Environments.all();

        List<String> header = prepend(SWEEP_HEADER, "start_fuel_ratio");
        try (CsvWriter csv = new CsvWriter(file, header)) {
            for (Env base : environments) {
                for (double ratio : ratios) {
                    int fuel = (int) Math.round(base.config().tankCapacity() * ratio);
                    fuel = Math.max(0, Math.min(base.config().tankCapacity(), fuel));
                    Env env = withConfig(base, base.config().toBuilder().startFuel(fuel).build());
                    for (double p : probabilities) {
                        int g = Math.min(2, env.failable().size());
                        SweepStats stats = sweep(env, p, g, options.runs());
                        csv.rowWithPrefix(fmt(ratio), sweepCells(env, p, g, options.runs(), stats));
                        printSweep("startFuel " + fuel, env, p, stats);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 5: tank capacity, keeping start-fuel and budget ratios approximately constant
    // ---------------------------------------------------------------------------------------------

    private static void runCapacityStudy(Options options) throws IOException {
        Path file = options.output().resolve("05_tank_capacity.csv");
        int[] capacities = {15, 30, 45, 60};
        double[] probabilities = {0.0, 0.4, 0.8};
        List<Env> environments = Environments.all();

        try (CsvWriter csv = new CsvWriter(file, SWEEP_HEADER)) {
            for (Env base : environments) {
                for (int capacity : capacities) {
                    double startRatio = base.config().startFuel() /
                            (double) base.config().tankCapacity();
                    int startFuel = Math.min(capacity, (int) Math.round(capacity * startRatio));
                    int budget = Math.max(1, (int) Math.round(base.config().budget() *
                            (capacity / (double) base.config().tankCapacity())));
                    TruckConfig cfg = base.config().toBuilder()
                            .tankCapacity(capacity)
                            .startFuel(startFuel)
                            .budget(budget)
                            .build();
                    Env env = withConfig(base, cfg);
                    for (double p : probabilities) {
                        writeSweep(csv, env, p, Math.min(2, env.failable().size()), options.runs());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 6: fuel consumption (litres burned per kilometre)
    // ---------------------------------------------------------------------------------------------

    private static void runConsumptionStudy(Options options) throws IOException {
        Path file = options.output().resolve("06_fuel_consumption.csv");
        int[] fuelPerKmValues = {1, 2, 3};
        double[] probabilities = {0.0, 0.4, 0.8};
        List<Env> environments = Environments.all();

        try (CsvWriter csv = new CsvWriter(file, SWEEP_HEADER)) {
            for (Env base : environments) {
                for (int fuelPerKm : fuelPerKmValues) {
                    // Larger common tank/budget prevents the high-consumption cases from becoming
                    // trivially impossible before the route/price trade-off can be observed.
                    TruckConfig cfg = base.config().toBuilder()
                            .tankCapacity(60)
                            .startFuel(45)
                            .budget(300)
                            .fuelStep(fuelPerKm)
                            .build();
                    Env env = withConfig(base, cfg);
                    for (double p : probabilities) {
                        writeSweep(csv, env, p, Math.min(2, env.failable().size()), options.runs());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Study 7: A* quality/runtime trade-off from fuel-purchase discretisation
    // ---------------------------------------------------------------------------------------------

    private static void runFuelStepStudy(Options options) throws IOException {
        Path file = options.output().resolve("07_fuel_step_search_tradeoff.csv");
        int[] steps = {1, 2, 5, 10};
        double[] probabilities = {0.0, 0.4};
        List<Env> environments = Environments.all();

        try (CsvWriter csv = new CsvWriter(file, SWEEP_HEADER)) {
            for (Env base : environments) {
                for (int step : steps) {
                    Env env = withConfig(base, base.config().toBuilder().fuelStep(step).build());
                    for (double p : probabilities) {
                        writeSweep(csv, env, p, Math.min(2, env.failable().size()), options.runs());
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Core execution and metrics
    // ---------------------------------------------------------------------------------------------

    private static void writeSweep(CsvWriter csv, Env env, double p, int g, int runs)
            throws IOException {
        SweepStats stats = sweep(env, p, g, runs);
        csv.row(sweepCells(env, p, g, runs, stats));
        printSweep("sweep", env, p, stats);
    }

    private static SweepStats sweep(Env env, double p, int g, int runs) {
        int baselineCost = allOpenMinimumCost(env);
        SweepStats stats = new SweepStats(baselineCost);

        for (long seed = 0; seed < runs; seed++) {
            CountingDecisionLogger counter = new CountingDecisionLogger();
            World world = World.stochastic(env.failable(), p, g, seed);
            OnlineReplanningAgent.Result result = new OnlineReplanningAgent().run(
                    world, env.network(), env.config(), new MinPriceHeuristic(), counter);
            stats.accept(result, counter);
        }
        return stats;
    }

    private static Object[] sweepCells(Env env, double p, int g, int runs, SweepStats s) {
        TruckConfig c = env.config();
        return new Object[] {
                env.id(), fmt(p), g, runs,
                c.tankCapacity(), c.startFuel(), c.budget(), c.fuelFor(1), c.fuelStep(),
                s.baselineCost,
                fmt(s.successRate()), fmt(s.ciLow()), fmt(s.ciHigh()),
                fmt(s.spentAll.mean()), fmt(s.spentAll.sd()),
                fmt(s.spentSuccess.mean()), fmt(s.spentSuccess.sd()), fmt(s.spentFailure.mean()),
                fmt(s.costOverheadSuccess.mean()), fmt(s.relativeOverheadPctSuccess.mean()),
                fmt(s.replansAll.mean()), fmt(s.replansAll.sd()), fmt(s.replansSuccess.mean()),
                fmt(s.actionsAll.mean()), fmt(s.actionsAll.sd()), fmt(s.actionsSuccess.mean()),
                fmt(s.offlineAll.mean()), fmt(s.offlineAll.sd()), fmt(s.offlineSuccess.mean()),
                fmt(s.expandedAll.mean()), fmt(s.expandedAll.sd()),
                fmt(s.evaluatedAll.mean()), fmt(s.evaluatedAll.sd()),
                fmt(s.planningMsAll.mean()), fmt(s.planningMsAll.sd()),
                s.failures.get(FailureReason.NO_INITIAL_PLAN),
                s.failures.get(FailureReason.NO_PLAN_AFTER_OUTAGE)
        };
    }

    private static Baseline deterministicBaseline(Env env) {
        TruckConfig cfg = env.config();
        State start = new State(env.network().startId(), cfg.startFuel(), cfg.budget(), Set.of());
        CountingDecisionLogger counter = new CountingDecisionLogger();
        long begin = System.nanoTime();
        List<Action> plan = new AStarPlanner().plan(
                start, env.network(), cfg, new MinPriceHeuristic(), counter);
        long nanos = System.nanoTime() - begin;
        if (plan == null) {
            return new Baseline(false, -1, 0,
                    counter.expandedStates(), counter.evaluatedActions(), nanos / 1_000_000.0);
        }
        return new Baseline(true, AStarPlanner.cost(plan, start, env.network(), cfg), plan.size(),
                counter.expandedStates(), counter.evaluatedActions(), nanos / 1_000_000.0);
    }

    /** Minimum all-open dollar cost with the same physical truck parameters and a relaxed budget. */
    private static int allOpenMinimumCost(Env env) {
        TruckConfig relaxed = env.config().toBuilder().budget(RELAXED_BUDGET).build();
        State start = new State(env.network().startId(), relaxed.startFuel(), relaxed.budget(), Set.of());
        List<Action> plan = new AStarPlanner().plan(start, env.network(), relaxed,
                new MinPriceHeuristic(), DecisionLogger.SILENT);
        if (plan == null) return -1;
        return AStarPlanner.cost(plan, start, env.network(), relaxed);
    }

    private static Env withConfig(Env env, TruckConfig cfg) {
        return new Env(env.id(), env.title(), env.description(),
                env.network(), env.failable(), cfg, env.maxOutages());
    }

    private static void printSweep(String label, Env env, double p, SweepStats s) {
        System.out.printf("[%-12s] %-12s p=%-3s success=%6.2f%% spent(success)=$%6.2f " +
                        "replans(all)=%5.2f expanded(all)=%7.2f%n",
                label, env.id(), fmt(p), 100.0 * s.successRate(),
                s.spentSuccess.mean(), s.replansAll.mean(), s.expandedAll.mean());
    }

    private static List<String> prepend(List<String> values, String first) {
        List<String> result = new ArrayList<>(values.size() + 1);
        result.add(first);
        result.addAll(values);
        return result;
    }

    private static String fmt(double value) {
        if (!Double.isFinite(value)) return "";
        return String.format(Locale.US, "%.6f", value);
    }

    private static void printUsage() {
        System.out.println("Usage: ResearchExperimentRunner [options]");
        System.out.println("  --runs=N          stochastic runs per configuration (default " +
                DEFAULT_RUNS + ")");
        System.out.println("  --output=DIR      CSV output directory (default experiment-results)");
        System.out.println("  --study=NAME      one of: " + String.join(", ", VALID_STUDIES));
        System.out.println("  --help            show this message");
        System.out.println();
        System.out.println("Recommended final-report run: --runs=1000 --study=all");
    }

    // ---------------------------------------------------------------------------------------------
    // Data structures
    // ---------------------------------------------------------------------------------------------

    private record Options(int runs, Path output, String study, boolean help) {
        static Options parse(String[] args) {
            int runs = DEFAULT_RUNS;
            Path output = Path.of("experiment-results");
            String study = "all";
            boolean help = false;

            for (String arg : args) {
                if (arg.equals("--help") || arg.equals("-h")) {
                    help = true;
                } else if (arg.startsWith("--runs=")) {
                    runs = Integer.parseInt(arg.substring("--runs=".length()));
                } else if (arg.startsWith("--output=")) {
                    output = Path.of(arg.substring("--output=".length()));
                } else if (arg.startsWith("--study=")) {
                    study = arg.substring("--study=".length()).toLowerCase(Locale.ROOT);
                } else {
                    throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }
            if (runs <= 0) throw new IllegalArgumentException("runs must be > 0");
            if (!VALID_STUDIES.contains(study)) {
                throw new IllegalArgumentException("Unknown study: " + study);
            }
            return new Options(1000, output, "all", help);
        }
    }

    private record Baseline(boolean success, int cost, int actions,
                            long expanded, long evaluated, double planningMs) { }

    private static final class SweepStats {
        private final int baselineCost;
        private int runs;
        private int successes;
        private final EnumMap<FailureReason, Integer> failures =
                new EnumMap<>(FailureReason.class);

        private final Summary spentAll = new Summary();
        private final Summary spentSuccess = new Summary();
        private final Summary spentFailure = new Summary();
        private final Summary costOverheadSuccess = new Summary();
        private final Summary relativeOverheadPctSuccess = new Summary();
        private final Summary replansAll = new Summary();
        private final Summary replansSuccess = new Summary();
        private final Summary actionsAll = new Summary();
        private final Summary actionsSuccess = new Summary();
        private final Summary offlineAll = new Summary();
        private final Summary offlineSuccess = new Summary();
        private final Summary expandedAll = new Summary();
        private final Summary evaluatedAll = new Summary();
        private final Summary planningMsAll = new Summary();

        private SweepStats(int baselineCost) {
            this.baselineCost = baselineCost;
            for (FailureReason reason : FailureReason.values()) failures.put(reason, 0);
        }

        private void accept(OnlineReplanningAgent.Result r, CountingDecisionLogger counter) {
            runs++;
            spentAll.add(r.spent());
            replansAll.add(r.replans());
            actionsAll.add(r.executed().size());
            offlineAll.add(r.finalState().closed().size());
            expandedAll.add(counter.expandedStates());
            evaluatedAll.add(counter.evaluatedActions());
            planningMsAll.add(r.planningNanos() / 1_000_000.0);

            if (r.success()) {
                successes++;
                spentSuccess.add(r.spent());
                replansSuccess.add(r.replans());
                actionsSuccess.add(r.executed().size());
                offlineSuccess.add(r.finalState().closed().size());
                if (baselineCost >= 0) {
                    double overhead = r.spent() - baselineCost;
                    costOverheadSuccess.add(overhead);
                    if (baselineCost > 0) {
                        relativeOverheadPctSuccess.add(100.0 * overhead / baselineCost);
                    }
                }
            } else {
                spentFailure.add(r.spent());
                failures.merge(r.failureReason(), 1, Integer::sum);
            }
        }

        private double successRate() {
            return runs == 0 ? Double.NaN : successes / (double) runs;
        }

        private double ciHalfWidth() {
            if (runs == 0) return Double.NaN;
            double p = successRate();
            return 1.96 * Math.sqrt(p * (1.0 - p) / runs);
        }

        private double ciLow() {
            return Math.max(0.0, successRate() - ciHalfWidth());
        }

        private double ciHigh() {
            return Math.min(1.0, successRate() + ciHalfWidth());
        }
    }

    /** Numerically stable online mean and sample standard deviation. */
    private static final class Summary {
        private long n;
        private double mean;
        private double m2;

        void add(double x) {
            n++;
            double delta = x - mean;
            mean += delta / n;
            m2 += delta * (x - mean);
        }

        double mean() { return n == 0 ? Double.NaN : mean; }
        double sd() { return n < 2 ? 0.0 : Math.sqrt(m2 / (n - 1)); }
    }

    private static final class CsvWriter implements AutoCloseable {
        private final BufferedWriter out;
        private final int columns;

        CsvWriter(Path path, List<String> header) throws IOException {
            Files.createDirectories(path.toAbsolutePath().getParent());
            out = Files.newBufferedWriter(path, StandardCharsets.UTF_8);
            columns = header.size();
            writeCells(header.toArray());
        }

        void row(Object... cells) throws IOException {
            if (cells.length != columns) {
                throw new IllegalArgumentException(
                        "CSV row has " + cells.length + " cells; expected " + columns);
            }
            writeCells(cells);
        }

        void rowWithPrefix(Object prefix, Object[] cells) throws IOException {
            Object[] combined = new Object[cells.length + 1];
            combined[0] = prefix;
            System.arraycopy(cells, 0, combined, 1, cells.length);
            row(combined);
        }

        private void writeCells(Object[] cells) throws IOException {
            for (int i = 0; i < cells.length; i++) {
                if (i > 0) out.write(',');
                out.write(escape(cells[i]));
            }
            out.newLine();
        }

        private String escape(Object value) {
            String s = value == null ? "" : value.toString();
            if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
                return '"' + s.replace("\"", "\"\"") + '"';
            }
            return s;
        }

        @Override
        public void close() throws IOException {
            out.close();
        }
    }
}
