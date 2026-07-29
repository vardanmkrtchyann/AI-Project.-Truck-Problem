package com.cs246.convoy.model;

/**
 * Truck and mission parameters, built with the fluent {@link Builder}. All money is whole dollars.
 * There is one fuel tank: filling it to {@code tankCapacity} is the goal, and driving burns from it.
 * {@code fuelStep} bounds how finely fuel is bought (and so bounds A*'s branching).
 */
public final class TruckConfig {

    private final int tankCapacity;
    private final int startFuel;
    private final int budget;
    private final int kmPerLiter; // fuel burned per km (usually 1)
    private final int fuelStep;

    private TruckConfig(Builder b) {
        this.tankCapacity = b.tankCapacity;
        this.startFuel = b.startFuel;
        this.budget = b.budget;
        this.kmPerLiter = b.kmPerLiter;
        this.fuelStep = b.fuelStep;
    }

    public int tankCapacity() { return tankCapacity; }
    public int startFuel() { return startFuel; }
    public int budget() { return budget; }
    public int fuelStep() { return fuelStep; }

    /** Fuel needed to drive the given distance. */
    public int fuelFor(int km) { return km * kmPerLiter; }

    public Builder toBuilder() {
        return new Builder()
                .tankCapacity(tankCapacity)
                .startFuel(startFuel)
                .budget(budget)
                .kmPerLiter(kmPerLiter)
                .fuelStep(fuelStep);
    }

    public static final class Builder {
        private int tankCapacity = 30;
        private int startFuel = 20;
        private int budget = 100;
        private int kmPerLiter = 1;
        private int fuelStep = 1;

        public Builder tankCapacity(int v) { this.tankCapacity = v; return this; }
        public Builder startFuel(int v) { this.startFuel = v; return this; }
        public Builder budget(int v) { this.budget = v; return this; }
        public Builder kmPerLiter(int v) { this.kmPerLiter = v; return this; }
        public Builder fuelStep(int v) { this.fuelStep = v; return this; }

        public TruckConfig build() { return new TruckConfig(this); }
    }
}
