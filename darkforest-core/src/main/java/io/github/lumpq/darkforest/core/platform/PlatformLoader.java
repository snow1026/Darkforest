package io.github.lumpq.darkforest.core.platform;

import io.github.lumpq.snowlib.Platform;

/** SnowLib이 감지한 플랫폼에 맞는 구현을 불러옵니다. */
public final class PlatformLoader {
    private static final String BASE = "io.github.lumpq.darkforest.platform.";

    private PlatformLoader() {}

    public static PlatformBridge load(Platform platform) {
        String type = switch (platform) {
            case PAPER -> BASE + "paper.PaperBridge";
            case FOLIA -> BASE + "folia.FoliaBridge";
            case SPIGOT -> BASE + "spigot.SpigotBridge";
        };
        try {
            return (PlatformBridge) Class.forName(type).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException("플랫폼 구현을 불러오지 못했습니다: " + type, e);
        }
    }
}
