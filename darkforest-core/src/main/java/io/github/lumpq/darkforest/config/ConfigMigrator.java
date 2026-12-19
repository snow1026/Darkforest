package io.github.lumpq.darkforest.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Adds missing bundled defaults without overwriting values explicitly configured by an operator. */
public final class ConfigMigrator {
    public record Result(int previousVersion, int currentVersion, int addedKeys, boolean changed) {}

    private ConfigMigrator() {}

    public static Result migrate(FileConfiguration config, ConfigurationSection defaults, int currentVersion) {
        int previousVersion = Math.max(0, config.getInt("config-version", 0));
        if (previousVersion > currentVersion) {
            return new Result(previousVersion, currentVersion, 0, false);
        }

        int addedKeys = mergeMissing(config, defaults, "");
        if (previousVersion < currentVersion) config.set("config-version", currentVersion);
        boolean changed = addedKeys > 0 || previousVersion < currentVersion;
        return new Result(previousVersion, currentVersion, addedKeys, changed);
    }

    private static int mergeMissing(FileConfiguration target, ConfigurationSection defaults, String prefix) {
        int addedKeys = 0;
        for (String key : defaults.getKeys(false)) {
            String path = prefix.isEmpty() ? key : prefix + "." + key;
            ConfigurationSection defaultSection = defaults.getConfigurationSection(key);
            if (defaultSection != null) {
                ConfigurationSection targetSection = target.getConfigurationSection(path);
                if (targetSection == null) {
                    if (target.contains(path)) continue;
                    target.createSection(path);
                }
                addedKeys += mergeMissing(target, defaultSection, path);
            } else if (!target.contains(path)) {
                target.set(path, defaults.get(key));
                addedKeys++;
            }
        }
        return addedKeys;
    }
}
