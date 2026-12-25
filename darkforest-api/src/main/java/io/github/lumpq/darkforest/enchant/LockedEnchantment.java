package io.github.lumpq.darkforest.enchant;

/**
 * 다시 굴려도 유지되도록 고정된 인챈트입니다.
 *
 * @param key 인챈트 key
 * @param level 고정된 레벨
 * @param permanent 영구 고정이면 {@code true}
 */
public record LockedEnchantment(String key, int level, boolean permanent) {}
