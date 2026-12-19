package io.github.lumpq.darkforest.enhance.lore;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/** Resolved lore options for an enhancement effect. */
public record LoreSpec(Boolean show, String name, String line, String lockedLine, String unit,
                       Integer decimals, Double scale, List<String> description,
                       String color, String valueColor) {
    public static final LoreSpec EMPTY = new LoreSpec(null, null, null, null, null, null, null, null, null, null);

    public static LoreSpec parse(ConfigurationSection section) {
        if (section == null) return EMPTY;
        List<String> description = null;
        if (section.isList("description")) description = section.getStringList("description");
        else if (section.isString("description")) description = List.of(section.getString("description", ""));
        return new LoreSpec(
                section.contains("show") ? section.getBoolean("show") : null,
                section.getString("name"), section.getString("line"), section.getString("locked-line"), section.getString("unit"),
                section.contains("decimals") ? section.getInt("decimals") : null,
                section.contains("scale") ? section.getDouble("scale") : null,
                description, section.getString("color"), section.getString("value-color"));
    }

    public LoreSpec over(LoreSpec base) {
        return new LoreSpec(pick(show, base.show), pick(name, base.name), pick(line, base.line),
                pick(lockedLine, base.lockedLine), pick(unit, base.unit), pick(decimals, base.decimals),
                pick(scale, base.scale), pick(description, base.description), pick(color, base.color),
                pick(valueColor, base.valueColor));
    }

    private static <T> T pick(T value, T fallback) { return value != null ? value : fallback; }

    public boolean shown() { return show == null || show; }
    public String unitOrEmpty() { return unit == null ? "" : unit; }
    public int decimalsOrDefault() { return decimals == null ? 2 : Math.max(0, decimals); }
    public double scaleOrOne() { return scale == null ? 1.0 : scale; }
    public List<String> descriptionOrEmpty() { return description == null ? List.of() : description; }
}
