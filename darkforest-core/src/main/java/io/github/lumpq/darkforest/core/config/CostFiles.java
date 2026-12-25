package io.github.lumpq.darkforest.core.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Loads shared cost and item definitions. */
public final class CostFiles {
    private CostFiles() {}

    public static YamlConfiguration loadCosts(JavaPlugin plugin) {
        try {
            return ConfigFiles.load(plugin, "costs.yml");
        } catch (Exception e) {
            throw new IllegalStateException("costs.yml 을 읽지 못했습니다.", e);
        }
    }

    public static YamlConfiguration loadItems(JavaPlugin plugin) {
        try {
            return ConfigFiles.load(plugin, "items.yml");
        } catch (Exception e) {
            throw new IllegalStateException("items.yml 을 읽지 못했습니다.", e);
        }
    }
}