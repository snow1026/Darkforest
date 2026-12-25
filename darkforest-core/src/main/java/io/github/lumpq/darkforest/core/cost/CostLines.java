package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.*;
import org.bukkit.configuration.ConfigurationSection;

/** GUI lore 에 비용을 표시하는 줄 형식 (lines: 섹션) */
public record CostLines(String header, String format, String free, String statusOk, String statusNo) {
    public static final CostLines DEFAULT = new CostLines("", "<gray>- <name> <white><amount><unit> <status>", "", "<green>✔", "<red>✘");

    public static CostLines parse(ConfigurationSection ls) {
        if (ls == null) return DEFAULT;
        return new CostLines(ls.getString("header", ""),
                ls.getString("format", DEFAULT.format()),
                ls.getString("free", ""),
                ls.getString("status-ok", DEFAULT.statusOk()),
                ls.getString("status-no", DEFAULT.statusNo()));
    }
}
