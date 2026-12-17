package io.github.lumpq.darkforest.mappings;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

public final class NameTagMappingBootstrap {
    private NameTagMappingBootstrap() {}

    public static AutoCloseable install(Plugin plugin, NameTagMappingResolver nameResolver) throws Exception {
        PaperMappingRegistry registry = PaperMappingRegistry.load(plugin.getClass().getClassLoader());
        String version = Bukkit.getMinecraftVersion();
        NameTagMappingAdapter adapter = registry.resolveNameTagAdapter(version)
                .orElseThrow(() -> new IllegalStateException("No name-tag adapter for Paper " + version));
        return adapter.install(plugin, nameResolver);
    }
}
