package io.github.lumpq.darkforest.core.common;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** 기능을 사용할 수 있는 월드 제한 (mode: all | whitelist | blacklist) */
public record WorldFilter(String mode, Set<String> list) {
    public boolean allows(String world) {
        String w = world.toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "whitelist" -> list.contains(w);
            case "blacklist" -> !list.contains(w);
            default -> true;
        };
    }

    /** restrictions.worlds 섹션 읽기 (null 가능) */
    public static WorldFilter parse(ConfigurationSection ws) {
        if (ws == null) return new WorldFilter("all", Set.of());
        Set<String> wl = new HashSet<>();
        for (String w : ws.getStringList("list")) wl.add(w.toLowerCase(Locale.ROOT));
        return new WorldFilter(ws.getString("mode", "all").toLowerCase(Locale.ROOT), wl);
    }
}
