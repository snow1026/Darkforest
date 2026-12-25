package io.github.lumpq.darkforest.nms.v1_21_9;

import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.darkforest.core.version.VersionProvider;
import io.github.lumpq.darkforest.nms.v1_21_9.nametag.NameTagPackets;
import io.github.lumpq.darkforest.platform.paper.PaperBridges;
import io.github.lumpq.darkforest.platform.paper.PaperPackFormatBridge;

public final class NmsProvider implements VersionProvider {
    @Override
    public VersionBridge create() {
        return PaperBridges.builder("v1_21_9")
                .nameTags(new NameTagPackets())
                .packFormat(new PaperPackFormatBridge(69))
                .build();
    }
}
