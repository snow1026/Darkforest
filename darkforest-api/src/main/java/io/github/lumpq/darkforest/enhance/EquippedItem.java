package io.github.lumpq.darkforest.enhance;

import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 장착 중인 강화 장비 한 칸입니다.
 *
 * @param slot 장착 위치
 * @param item 장착한 아이템
 * @param rule 아이템이 속한 강화 그룹
 * @param level 강화 단계
 */
public record EquippedItem(EquipmentSlot slot, ItemStack item, EnhanceRule rule, int level) {}
