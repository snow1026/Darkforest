package io.github.lumpq.darkforest.core.snow;

import org.bukkit.plugin.Plugin;

/**
 * SnowLibrary 사용 가능 여부를 확인합니다. SnowLibrary는 선택 의존성입니다.
 *
 * <p>SnowLibrary 타입을 직접 쓰는 클래스는 이 패키지에만 두고, {@link #available(Plugin)}이 참일 때만 호출하세요.
 * 그래야 SnowLibrary가 없는 서버에서 해당 클래스가 로드되지 않습니다.
 */
public final class SnowSupport {
    private SnowSupport() {}

    public static boolean available(Plugin plugin) {
        return plugin.getServer().getPluginManager().isPluginEnabled("SnowLibrary");
    }
}
