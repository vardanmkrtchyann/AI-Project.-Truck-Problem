package com.cs246.convoy.model;

/**
 * A node in the road network: a fuel station (or a non-selling origin node).
 * Whether a station is OPEN or CLOSED is a runtime fact kept in the {@link State}, not here.
 */
public final class Station {

    private final int id;
    private final String name;
    private final int pricePerLiter; // dollars; meaningful only if it sells fuel
    private final boolean sellsFuel;

    private Station(int id, String name, int pricePerLiter, boolean sellsFuel) {
        this.id = id;
        this.name = name;
        this.pricePerLiter = pricePerLiter;
        this.sellsFuel = sellsFuel;
    }

    public static Station selling(int id, String name, int pricePerLiter) {
        return new Station(id, name, pricePerLiter, true);
    }

    public static Station nonSelling(int id, String name) {
        return new Station(id, name, 0, false);
    }

    public int id() { return id; }
    public String name() { return name; }
    public int pricePerLiter() { return pricePerLiter; }
    public boolean sellsFuel() { return sellsFuel; }

    @Override
    public String toString() {
        return sellsFuel ? name + "($" + pricePerLiter + "/L)" : name + "(no fuel)";
    }
}
