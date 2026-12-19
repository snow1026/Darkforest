package io.github.lumpq.darkforest.nametag.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import io.github.lumpq.darkforest.nametag.NameTagMappingResolver;
import org.bukkit.plugin.Plugin;

public interface NameTagAdapter extends VersionedAdapter {
    AutoCloseable install(Plugin plugin, NameTagMappingResolver resolver) throws Exception;
}
