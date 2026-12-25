package io.github.lumpq.darkforest.core.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Loads feature-specific YAML files while preserving the existing configuration access paths. */
public final class ConfigFiles {
    private record MainFile(String path, List<String> roots) {}

    private static final List<MainFile> MAIN_FILES = List.of(
            new MainFile("world.yml", List.of("world")),
            new MainFile("registry.yml", List.of("registry")),
            new MainFile("enhance/logging.yml", List.of("logging")),
            new MainFile("end.yml", List.of("end-access", "end-fall", "dragon", "end-close", "end-city", "structure-loot", "messages")),
            new MainFile("nether.yml", List.of("nether-fire", "warden-drop")),
            new MainFile("family.yml", List.of("family")),
            new MainFile("auth.yml", List.of("auth")),
            new MainFile("evaluation.yml", List.of("evaluation")),
            new MainFile("avatar.yml", List.of("avatar")),
            new MainFile("gamerules.yml", List.of("gamerules"))
    );

    private ConfigFiles() {}

    /** Combines split feature files into the in-memory section consumed by the existing parser. */
    public static YamlConfiguration loadFeature(JavaPlugin plugin, String basePath, Map<String, List<String>> splitFiles)
            throws IOException, InvalidConfigurationException {
        YamlConfiguration base = load(plugin, basePath);
        for (Map.Entry<String, List<String>> entry : splitFiles.entrySet()) {
            YamlConfiguration extra = load(plugin, entry.getKey());
            extra.options().copyDefaults(true);
            for (String root : entry.getValue()) {
                copySection(extra, base, root);
            }
        }
        return base;
    }

    /** Copies all bundled feature sections into JavaPlugin's in-memory config. */
    public static void loadMain(JavaPlugin plugin, FileConfiguration target) throws IOException, InvalidConfigurationException {
        for (MainFile entry : MAIN_FILES) {
            YamlConfiguration yaml = load(plugin, entry.path());
            yaml.options().copyDefaults(true);
            for (String root : entry.roots()) copySection(yaml, target, root);
        }
    }

    public static YamlConfiguration load(JavaPlugin plugin, String path) throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) plugin.saveResource(path, false);

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().parseComments(true);
        yaml.load(file);
        try (InputStream input = plugin.getResource(path)) {
            if (input != null) {
                YamlConfiguration defaults = new YamlConfiguration();
                defaults.options().parseComments(true);
                defaults.load(new InputStreamReader(input, StandardCharsets.UTF_8));
                yaml.setDefaults(defaults);
            }
        }
        return yaml;
    }

    static void copySection(ConfigurationSection source, ConfigurationSection target, String root) {
        ConfigurationSection section = source.getConfigurationSection(root);
        if (section == null) return;
        target.set(root, null);
        copyValues(section, target.createSection(root));
    }

    private static void copyValues(ConfigurationSection source, ConfigurationSection target) {
        for (String key : source.getKeys(false)) {
            ConfigurationSection child = source.getConfigurationSection(key);
            if (child == null) {
                target.set(key, source.get(key));
            } else {
                copyValues(child, target.createSection(key));
            }
        }
    }
}