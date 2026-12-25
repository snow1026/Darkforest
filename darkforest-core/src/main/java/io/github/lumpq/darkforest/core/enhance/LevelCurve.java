package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.enhance.Curve;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;

/** 설정으로 만든 {@link Curve}. {@code levels} 표가 있으면 표를, 없으면 {@code total}을 단계에 고르게 나눈 값을 사용합니다. */
record LevelCurve(int from, int to, double total, TreeMap<Integer, Double> steps) implements Curve {
    static LevelCurve parse(ConfigurationSection section, int defaultFrom) {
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
        return new LevelCurve(section.getInt("from-level", defaultFrom), section.getInt("to-level", 0),
                section.getDouble("total", 0), steps);
    }

    @Override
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
