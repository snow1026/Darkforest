package io.github.lumpq.darkforest.core.version.nametag;

import java.util.UUID;

public interface NameTagMappingResolver {
    NameTagMapping byUuid(UUID uuid);
    NameTagMapping byMinecraftName(String minecraftName);
}
