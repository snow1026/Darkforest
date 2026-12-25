package io.github.lumpq.darkforest.core.config;

import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.configuration.ConfigurationSection;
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
            new MainFile("world.yml", List.of("world", "gamerules", "nether-fire", "warden-drop", "item-rules",
                    "end-access", "end-fall", "dragon", "end-close", "end-city", "structure-loot", "end-messages")),
            new MainFile("players.yml", List.of("auth", "evaluation", "avatar")),
            new MainFile("team.yml", List.of("family", "game")),
            new MainFile("pylon.yml", List.of("pylon", "pylon-menu")));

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

    /**
     * 파일 안의 한 구역. 파일에 구역이 없으면 JAR의 기본 구역 전체를 사용합니다. 기본값으로만 채운 구역은 키 목록이
     * 비어 보이기 때문에 이름을 자유롭게 정하는 구역(비용 그룹, 능력 대상 등)은 이 메서드로 읽어야 합니다.
     *
     * @return 어디에도 없으면 null
     */
    public static ConfigurationSection section(YamlConfiguration yaml, String path) {
        return yaml.isSet(path) || yaml.getDefaults() == null ? yaml.getConfigurationSection(path) : yaml.getDefaults().getConfigurationSection(path);
    }

    /** 예전처럼 여러 파일로 나뉜 설정이 있으면 묶음 파일로 옮김. 파일을 읽기 전에 한 번 호출 */
    public void migrate() throws IOException {
        new LegacyConfigs(plugin.getDataFolder().toPath(), plugin::getResource, plugin.getLogger()).migrate();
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
