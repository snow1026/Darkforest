package io.github.lumpq.darkforest.nms.v26_2;

import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.darkforest.core.version.VersionProvider;
import io.github.lumpq.darkforest.nms.v26_2.nametag.NameTagPackets;

public final class NmsProvider implements VersionProvider {
    @Override
    public VersionBridge create() {
        return new VersionBridge("v26_2", new NameTagPackets());
    }
}
