package io.github.lumpq.darkforest.enhance.api;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;

/** Maps enhancement levels to cumulative effect values. */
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

    public static Curve parse(ConfigurationSection section, int defaultFrom) {
        int from = section.getInt("from-level", defaultFrom);
        int to = section.getInt("to-level", 0);
        double total = section.getDouble("total", 0);
        TreeMap<Integer, Double> steps = new TreeMap<>();
        ConfigurationSection levels = section.getConfigurationSection("levels");
        if (levels != null) {
            for (String key : levels.getKeys(false)) {
                try {
                    String[] range = key.split("-");
                    int start = Integer.parseInt(range[0].trim());
                    int end = range.length > 1 ? Integer.parseInt(range[1].trim()) : start;
                    for (int level = start; level <= end; level++) steps.put(level, levels.getDouble(key));
                } catch (NumberFormatException ignored) { }
            }
        }
        return new Curve(from, to, total, steps);
    }

    public double at(int level, int itemMax) {
        if (!steps.isEmpty()) {
            Map.Entry<Integer, Double> entry = steps.floorEntry(level);
            return entry == null ? 0 : entry.getValue();
        }
        int end = to > 0 ? to : itemMax;
        if (level < from || end < from) return 0;
        double fraction = (double) (Math.min(level, end) - from + 1) / (end - from + 1);
        return total * fraction;
    }
}
