package com.cs246.convoy.demo;

import java.util.HashMap;
import java.util.Map;

/** Fixed SVG coordinates for known demo maps (id → [x,y]). */
public final class DemoLayouts {

    private DemoLayouts() { }

    public static Map<Integer, double[]> forEnv(String envId) {
        return switch (envId) {
            case "E6-complex" -> complexHub();
            case "E1-triangle" -> triangle();
            case "E3-star" -> star();
            case "E7-city" -> cityRing();
            case "E8-grid" -> gridTown();
            default -> Map.of();
        };
    }

    public static Map<Integer, double[]> complexHub() {
        Map<Integer, double[]> m = new HashMap<>();
        m.put(0, new double[]{70, 230});   // Start
        m.put(1, new double[]{260, 230});  // Hub
        m.put(2, new double[]{480, 70});   // C
        m.put(3, new double[]{560, 180});  // D
        m.put(4, new double[]{560, 300});  // B
        m.put(5, new double[]{480, 400});  // E
        return m;
    }

    public static Map<Integer, double[]> triangle() {
        Map<Integer, double[]> m = new HashMap<>();
        m.put(0, new double[]{80, 210});
        m.put(1, new double[]{280, 210});
        m.put(2, new double[]{500, 90});
        m.put(3, new double[]{500, 330});
        return m;
    }

    public static Map<Integer, double[]> star() {
        Map<Integer, double[]> m = new HashMap<>();
        m.put(0, new double[]{70, 220});
        m.put(1, new double[]{260, 220});
        m.put(2, new double[]{480, 80});
        m.put(3, new double[]{560, 220});
        m.put(4, new double[]{480, 360});
        return m;
    }

    /** E7 city ring — 10 nodes. */
    public static Map<Integer, double[]> cityRing() {
        Map<Integer, double[]> m = new HashMap<>();
        m.put(0, new double[]{60, 230});   // Start
        m.put(1, new double[]{280, 60});   // North
        m.put(2, new double[]{480, 100});  // NE
        m.put(3, new double[]{620, 230});  // East (cheap)
        m.put(4, new double[]{480, 360});  // SE
        m.put(5, new double[]{280, 400});  // South
        m.put(6, new double[]{140, 360});  // SW
        m.put(7, new double[]{100, 230});  // West
        m.put(8, new double[]{140, 100});  // NW
        m.put(9, new double[]{300, 230});  // Center
        return m;
    }

    /** E8 grid town — 10 nodes (Start + 3×3). */
    public static Map<Integer, double[]> gridTown() {
        Map<Integer, double[]> m = new HashMap<>();
        m.put(0, new double[]{50, 230});   // Start
        m.put(1, new double[]{200, 80});   // A
        m.put(2, new double[]{380, 80});   // B
        m.put(3, new double[]{560, 80});   // C
        m.put(4, new double[]{200, 230});  // D
        m.put(5, new double[]{380, 230});  // E cheap
        m.put(6, new double[]{560, 230});  // F
        m.put(7, new double[]{200, 380});  // G
        m.put(8, new double[]{380, 380});  // H
        m.put(9, new double[]{560, 380});  // I
        return m;
    }
}
