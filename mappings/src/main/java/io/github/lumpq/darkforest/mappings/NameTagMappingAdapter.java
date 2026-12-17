package io.github.lumpq.darkforest.mappings;

import org.bukkit.plugin.Plugin;

public interface NameTagMappingAdapter extends PaperMappingAdapter {
    AutoCloseable install(Plugin plugin, NameTagMappingResolver nameResolver) throws Exception;
}
