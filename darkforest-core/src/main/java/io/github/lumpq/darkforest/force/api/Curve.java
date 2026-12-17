package io.github.lumpq.darkforest.force.api;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;

/** 강화 단계 -> 누적 수치 */
public final class Curve {
    private final int from;
    private final int to;
    private final double total;
    private final TreeMap<Integer, Double> steps;

    private Curve(int from, int to, double total, TreeMap<Integer, Double> steps) {
        this.from = from;
        this.to = to;
        this.total = total;
        this.steps = steps;
    }

    public static Curve parse(ConfigurationSection s, int defaultFrom) {
        int from = s.getInt("from-level", defaultFrom);
        int to = s.getInt("to-level", 0);
        double total = s.getDouble("total", 0);
        TreeMap<Integer, Double> steps = new TreeMap<>();
        ConfigurationSection lv = s.getConfigurationSection("levels");
        if (lv != null) {
            for (String key : lv.getKeys(false)) {
                try {
                    String[] sp = key.split("-");
                    int a = Integer.parseInt(sp[0].trim());
                    int b = sp.length > 1 ? Integer.parseInt(sp[1].trim()) : a;
                    for (int i = a; i <= b; i++) steps.put(i, lv.getDouble(key));
                } catch (NumberFormatException ignored) { }
            }
        }
        return new Curve(from, to, total, steps);
    }

    public double at(int level, int itemMax) {
        if (!steps.isEmpty()) {
            Map.Entry<Integer, Double> e = steps.floorEntry(level);
            return e == null ? 0 : e.getValue();
        }
        int end = to > 0 ? to : itemMax;
        if (level < from || end < from) return 0;
        double frac = (double) (Math.min(level, end) - from + 1) / (end - from + 1);
        return total * frac;
    }
}
