package io.github.lumpq.darkforest.nms.v26_3;

import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.darkforest.core.version.VersionProvider;
import io.github.lumpq.darkforest.nms.v26_3.nametag.NameTagPackets;
import io.github.lumpq.darkforest.platform.paper.PaperBridges;
import io.github.lumpq.darkforest.platform.paper.PaperPackFormatBridge;

public final class NmsProvider implements VersionProvider {
    @Override
    public VersionBridge create() {
        return PaperBridges.builder("v26_3")
                .nameTags(new NameTagPackets())
                .packFormat(new PaperPackFormatBridge(97, 1))
                .build();
    }
}
