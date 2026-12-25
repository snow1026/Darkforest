package io.github.lumpq.darkforest.core.common;

import org.bukkit.Server;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommonConfigTest {
    @TempDir
    Path dataFolder;

    @Test
    void loadsSharedSettingsWithoutSnowLibrary() {
        Plugin plugin = plugin(Map.of(
                "feedback.yml", "effects:\n  enabled: true\nitem-hover:\n  enabled: false\nsounds: {}\n",
                "costs.yml", "display:\n  format: '<name>: <amount>'\n"));

        CommonConfig config = new CommonConfig(plugin);
        config.reload();

        assertTrue(config.effectsEnabled());
        assertEquals("<name>: <amount>", config.costLines(null).getString("format"));
        assertTrue(Files.exists(dataFolder.resolve("feedback.yml")));
        assertTrue(Files.exists(dataFolder.resolve("costs.yml")));
    }

    private Plugin plugin(Map<String, String> resources) {
        PluginManager pluginManager = proxy(PluginManager.class, (instance, method, args) -> {
            if (method.getName().equals("isPluginEnabled")) return false;
            return defaultValue(method.getReturnType());
        });
        Server server = proxy(Server.class, (instance, method, args) -> {
            if (method.getName().equals("getPluginManager")) return pluginManager;
            return defaultValue(method.getReturnType());
        });

        return proxy(Plugin.class, (instance, method, args) -> switch (method.getName()) {
            case "getDataFolder" -> dataFolder.toFile();
            case "getServer" -> server;
            case "getLogger" -> Logger.getLogger("CommonConfigTest");
            case "getResource" -> resource(resources, (String) args[0]);
            case "saveResource" -> {
                String path = (String) args[0];
                Path target = dataFolder.resolve(path);
                Files.createDirectories(target.getParent());
                try (InputStream input = resource(resources, path)) {
                    Files.copy(input, target);
                }
                yield null;
            }
            default -> defaultValue(method.getReturnType());
        });
    }

    private static InputStream resource(Map<String, String> resources, String path) {
        String content = resources.get(path);
        return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        return 0;
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}