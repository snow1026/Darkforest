package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.VersionBridge;

/** 모든 지원 버전에서 같은 Paper API로 동작하는 구현을 미리 채운 builder를 제공합니다. */
public final class PaperBridges {
    private PaperBridges() {}

    /** 버전 모듈은 {@code nameTags}와 {@code packFormat}만 추가하면 됩니다. */
    public static VersionBridge.Builder builder(String id) {
        return VersionBridge.builder(id)
                .attributes(new PaperAttributeBridge())
                .avatars(new PaperAvatarBridge())
                .enchants(new PaperEnchantBridge())
                .items(new PaperItemBridge())
                .registries(new PaperRegistryBridge())
                .text(new PaperTextBridge());
    }
}
