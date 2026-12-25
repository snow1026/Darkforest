package io.github.lumpq.darkforest.core.config;

import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 모든 설정 파일을 SnowLib의 {@link SnowConfig}로 읽습니다. 파일이 없으면 JAR의 기본 파일을 복사하고,
 * 파일에 빠진 키는 JAR의 기본값으로 읽습니다. 문법이 잘못된 파일은 이전 내용을 유지합니다.
 */
public final class Configs {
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
            new MainFile("gamerules.yml", List.of("gamerules")));

    private final Plugin plugin;
    private final Map<String, SnowConfig> files = new ConcurrentHashMap<>();

    public Configs(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 파일을 다시 읽어 반환 */
    public YamlConfiguration load(String path) {
        SnowConfig config = files.get(path);
        if (config == null) {
            config = SnowConfig.of(plugin, path).load();
            files.put(path, config);
        } else {
            config.reload();
        }
        YamlConfiguration yaml = config.yaml();
        try (InputStream input = plugin.getResource(path)) {
            if (input != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
        return yaml;
    }

    /** 여러 파일로 나뉜 기능 설정을 하나로 합침. splitFiles는 파일 경로와 가져올 최상위 키 */
    public YamlConfiguration loadFeature(String basePath, Map<String, List<String>> splitFiles) {
        YamlConfiguration base = load(basePath);
        YamlConfiguration merged = new YamlConfiguration();
        try {
            merged.loadFromString(base.saveToString()); // 등록된 설정 원본은 바꾸지 않음
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException(basePath + " 을(를) 읽지 못했습니다.", e);
        }
        if (base.getDefaults() != null) merged.setDefaults(base.getDefaults());
        splitFiles.forEach((path, roots) -> {
            YamlConfiguration extra = load(path);
            for (String root : roots) copy(extra, merged, root);
        });
        return merged;
    }

    /** 기능별 파일의 내용을 플러그인의 config.yml 메모리 사본에 합침. 파일은 바꾸지 않음 */
    public void loadMain(FileConfiguration target) {
        for (MainFile file : MAIN_FILES) {
            YamlConfiguration yaml = load(file.path());
            for (String root : file.roots()) copy(yaml, target, root);
        }
    }

    /** 기본값까지 포함해 복사 */
    static void copy(ConfigurationSection source, ConfigurationSection target, String root) {
        ConfigurationSection section = source.getConfigurationSection(root);
        if (section == null) {
            if (source.get(root) != null) target.set(root, source.get(root));
            return;
        }
        target.set(root, null);
        copyValues(section, target.createSection(root));
    }

    private static void copyValues(ConfigurationSection source, ConfigurationSection target) {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>(source.getKeys(false));
        ConfigurationSection defaults = source.getDefaultSection();
        if (defaults != null) keys.addAll(defaults.getKeys(false));
        for (String key : keys) {
            ConfigurationSection child = source.getConfigurationSection(key);
            if (child != null) copyValues(child, target.createSection(key));
            else target.set(key, source.get(key));
        }
    }
}
