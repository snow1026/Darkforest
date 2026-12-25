package io.github.lumpq.darkforest.nms.v1_21_11;

import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.darkforest.core.version.VersionProvider;
import io.github.lumpq.darkforest.nms.v1_21_11.nametag.NameTagPackets;

public final class NmsProvider implements VersionProvider {
    @Override
    public VersionBridge create() {
        return new VersionBridge("v1_21_11", new NameTagPackets());
    }
}
