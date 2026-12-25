package io.github.lumpq.darkforest.core.util;

import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;

/**
 * 재료, 인챈트, 속성처럼 게임이 제공하는 값의 키를 읽습니다.
 *
 * <p>Spigot은 {@code getKey()} 대신 {@code getKeyOrThrow()}를 권장하지만 Paper에는 그 메서드가 없어
 * {@link NoSuchMethodError}가 발생합니다. 세 플랫폼에 모두 있는 {@link Keyed#getKey()}만 사용하세요.
 */
public final class Keys {
    private Keys() {}

    public static NamespacedKey of(Keyed value) { return value.getKey(); }
}
