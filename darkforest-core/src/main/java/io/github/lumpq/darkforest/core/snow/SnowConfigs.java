package io.github.lumpq.darkforest.core.snow;

import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** SnowLibrary 설정 registry에 등록된 파일을 읽습니다. {@code /snowlib reload}로도 다시 읽을 수 있습니다. */
public final class SnowConfigs {
    private final Plugin plugin;
    private final Map<String, SnowConfig> configs = new HashMap<>();

    public SnowConfigs(Plugin plugin) {
        this.plugin = plugin;
    }

    public void reload(String path, Consumer<YamlConfiguration> listener) {
        SnowConfig existing = configs.get(path);
        if (existing != null) {
            existing.reload(); // 등록해 둔 listener가 호출됨
            return;
        }
        SnowConfig config = SnowConfig.of(plugin, path);
        config.onReload(() -> listener.accept(config.yaml())).load();
        configs.put(path, config);
        listener.accept(config.yaml());
    }
}
