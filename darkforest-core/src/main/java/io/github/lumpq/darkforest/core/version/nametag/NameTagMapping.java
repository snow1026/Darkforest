package io.github.lumpq.darkforest.core.version.nametag;

import java.util.Objects;

public record NameTagMapping(String minecraftName, String userName) {
    public NameTagMapping {
        Objects.requireNonNull(minecraftName, "minecraftName");
        Objects.requireNonNull(userName, "userName");
    }
}
