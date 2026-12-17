package io.github.lumpq.darkforest.mappings;

import java.util.UUID;

public interface NameTagMappingResolver {
    NameTagMapping byUuid(UUID uuid);

    NameTagMapping byMinecraftName(String minecraftName);
}