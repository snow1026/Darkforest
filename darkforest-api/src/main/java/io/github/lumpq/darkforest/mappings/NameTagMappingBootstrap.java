package io.github.lumpq.darkforest.mappings;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

public final class NameTagMappingBootstrap {
    private NameTagMappingBootstrap() {}

    public static AutoCloseable install(Plugin plugin, NameTagMappingResolver nameResolver) throws Exception {
        PaperMappingRegistry registry = PaperMappingRegistry.load(plugin.getClass().getClassLoader());
        Object server = Bukkit.getServer();
        ServerPlatform platform = ServerPlatform.detect(Bukkit.getName(), server.getClass().getName(),
                Bukkit.getVersion(), hasMethod(server, "getGlobalRegionScheduler"));
        String version = minecraftVersion(server);
        NameTagMappingAdapter adapter = registry.resolveNameTagAdapter(platform.id(), version)
                .orElseThrow(() -> new IllegalStateException(
                        "No name-tag adapter for " + platform.id() + " " + version));
        plugin.getLogger().info("Name-tag mapping adapter ready: " + platform.id() + " " + version);
        return adapter.install(plugin, nameResolver);
    }

    private static String minecraftVersion(Object server) {
        try {
            return String.valueOf(server.getClass().getMethod("getMinecraftVersion").invoke(server));
        } catch (ReflectiveOperationException | LinkageError ignored) {
            String version = Bukkit.getBukkitVersion();
            int separator = version.indexOf('-');
            return separator < 0 ? version : version.substring(0, separator);
        }
    }

    private static boolean hasMethod(Object target, String method) {
        try {
            target.getClass().getMethod(method);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }
}
