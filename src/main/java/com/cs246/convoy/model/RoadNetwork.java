package com.cs246.convoy.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An undirected, weighted graph of {@link Station}s. Edge weight = distance in km. There is no
 * destination node: the goal (tanker filled) is defined on the {@link State}, so success can happen
 * anywhere.
 */
public final class RoadNetwork {

    private final Map<Integer, Station> stations = new HashMap<>();
    private final Map<Integer, Map<Integer, Integer>> edges = new HashMap<>(); // a -> (b -> km)
    private int startId = -1;

    public RoadNetwork addStation(Station s) {
        stations.put(s.id(), s);
        edges.put(s.id(), new LinkedHashMap<>());
        return this;
    }

    public RoadNetwork addEdge(int a, int b, int km) {
        edges.get(a).put(b, km);
        edges.get(b).put(a, km);
        return this;
    }

    public RoadNetwork setStart(int id) {
        this.startId = id;
        return this;
    }

    public int startId() { return startId; }

    public Station station(int id) { return stations.get(id); }

    public List<Station> stations() { return new ArrayList<>(stations.values()); }

    /** neighbourId -> distanceKm for the given station. */
    public Map<Integer, Integer> neighbours(int id) { return edges.get(id); }
}
