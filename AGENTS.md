# AGENTS.md

## Cursor Cloud specific instructions

This is a single-module **Java 17+ / Maven** command-line project (the "Truck Refueling Problem"
A* search demo). There are no long-running services, servers, or databases — everything runs as a
short-lived CLI process.

- Toolchain: JDK 21 and Maven 3.8 are preinstalled in the environment snapshot. The startup update
  script only pre-fetches Maven dependencies (`mvn dependency:go-offline`); it does not build or run.
- Standard commands are documented in `README.md` ("How to run"):
  - Tests: `mvn test`
  - Run the demo (main entrypoint `com.cs246.convoy.app.Main`): `mvn exec:java`
- There is no lint tooling configured (no Checkstyle/Spotless/etc.); the compiler is the only static
  check. Compile with `mvn compile` (or `mvn test-compile`).
- Additional runnable entrypoints exist besides `Main` (e.g. `com.cs246.convoy.app.ExperimentRunner`,
  `com.cs246.convoy.app.ResearchExperimentRunner`). Run one explicitly with
  `mvn exec:java -Dexec.mainClass=com.cs246.convoy.app.ResearchExperimentRunner`.
- Scenario 3 of the demo is stochastic but uses fixed seeds, so `mvn exec:java` output is
  deterministic across runs.
