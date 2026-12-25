package io.github.lumpq.darkforest.core.config;

import io.github.lumpq.darkforest.core.snow.SnowConfigs;
import io.github.lumpq.darkforest.core.snow.SnowSupport;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** 공용 설정 파일을 읽습니다. SnowLibrary가 있으면 그 설정 registry를, 없으면 YAML 파일을 직접 사용합니다. */
public final class ManagedConfigs {
    private final Plugin plugin;
    private SnowConfigs snow;

    public ManagedConfigs(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 파일을 읽어 listener에 전달합니다. JAR 안의 기본값은 빠진 키를 채우는 데만 쓰입니다. */
    public void reload(String path, Consumer<YamlConfiguration> listener) {
        Consumer<YamlConfiguration> withDefaults = yaml -> {
            applyDefaults(path, yaml);
            listener.accept(yaml);
        };
        if (SnowSupport.available(plugin)) {
            if (snow == null) snow = new SnowConfigs(plugin);
            snow.reload(path, withDefaults);
            return;
        }
        snow = null;
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) plugin.saveResource(path, false);
        withDefaults.accept(YamlConfiguration.loadConfiguration(file));
    }

    private void applyDefaults(String path, YamlConfiguration yaml) {
        try (InputStream input = plugin.getResource(path)) {
            if (input != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
    }
}
