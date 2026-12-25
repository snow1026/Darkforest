package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/** 설정의 {@code lore} 섹션을 {@link LoreSpec}으로 읽습니다. */
public final class LoreSpecs {
    private LoreSpecs() {}

    public static LoreSpec parse(ConfigurationSection section) {
        if (section == null) return LoreSpec.EMPTY;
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
}
