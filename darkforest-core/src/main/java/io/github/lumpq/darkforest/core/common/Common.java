package io.github.lumpq.darkforest.core.common;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.Locale;

/**
 * 강화(enhance) 와 랜덤 인챈트(enchant) 가 함께 쓰는 공용 도구 모음.
 * 플러그인 인스턴스마다 별도로 생성해 사용합니다.
 */
public final class Common {
    private final Plugin plugin;

    public Common(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 플러그인 네임스페이스의 키 (PDC 용) */
    public NamespacedKey key(String name) { return new NamespacedKey(plugin, name); }

    /** config.yml 의 debug: true 일 때만 콘솔에 출력 */
    public void debug(String message) {
        if (plugin.getConfig().getBoolean("debug", false)) plugin.getLogger().info("[debug] " + message);
    }

    /** 숫자 표시: 정수면 소수점 없이, 아니면 소수 둘째 자리까지 */
    public static String fmt(double d) {
        return d == Math.floor(d) && !Double.isInfinite(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }
}
