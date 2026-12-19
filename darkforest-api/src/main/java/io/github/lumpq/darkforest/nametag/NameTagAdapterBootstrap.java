package io.github.lumpq.darkforest.nametag;

import io.github.lumpq.darkforest.adapter.PaperAdapters;
import io.github.lumpq.darkforest.nametag.adapter.NameTagAdapter;
import org.bukkit.plugin.Plugin;

public final class NameTagAdapterBootstrap {
    private NameTagAdapterBootstrap() {}

    public static AutoCloseable install(Plugin plugin, NameTagMappingResolver resolver) throws Exception {
        NameTagAdapter adapter = PaperAdapters.current().nameTag();
        plugin.getLogger().info("Paper name-tag adapter ready: " + adapter.minecraftVersion());
        return adapter.install(plugin, resolver);
    }
}
