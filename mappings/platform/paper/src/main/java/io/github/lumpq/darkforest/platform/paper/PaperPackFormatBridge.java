package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.pack.PackFormat;
import io.github.lumpq.darkforest.core.version.pack.PackFormatBridge;

/** 버전 모듈이 지정한 리소스팩 형식 번호입니다. 최댓값은 같은 주 번호 전체를 뜻합니다. */
public record PaperPackFormatBridge(PackFormat minimum, PackFormat maximum) implements PackFormatBridge {
    public PaperPackFormatBridge(int major) {
        this(new PackFormat(major, null), new PackFormat(major, null));
    }

    public PaperPackFormatBridge(int major, int minor) {
        this(new PackFormat(major, minor), new PackFormat(major, null));
    }
}
