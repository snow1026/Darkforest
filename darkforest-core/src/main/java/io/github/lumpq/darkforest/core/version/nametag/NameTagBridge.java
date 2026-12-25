package io.github.lumpq.darkforest.core.version.nametag;

import org.bukkit.plugin.Plugin;

public interface NameTagBridge {
    AutoCloseable install(Plugin plugin, NameTagMappingResolver resolver) throws Exception;
}
