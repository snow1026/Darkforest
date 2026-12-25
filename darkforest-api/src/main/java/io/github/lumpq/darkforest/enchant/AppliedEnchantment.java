package io.github.lumpq.darkforest.enchant;

import org.bukkit.enchantments.Enchantment;

/**
 * 굴림으로 아이템에 붙은 인챈트입니다.
 *
 * @param key 인챈트 key
 * @param enchantment Bukkit 인챈트
 * @param level 부여된 레벨
 */
public record AppliedEnchantment(String key, Enchantment enchantment, int level) {}
