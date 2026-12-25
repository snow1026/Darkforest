package io.github.lumpq.darkforest.cost;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * 비용을 확인하거나 받거나 되돌릴 때 전달되는 정보입니다.
 *
 * @param player 비용을 내는 플레이어
 * @param target 강화하거나 인챈트할 아이템
 * @param targetSlot 대상 아이템의 인벤토리 칸. 비용으로 소모하면 안 됨. 칸이 없으면 음수
 * @param group 강화 그룹 이름. 인챈트에서는 재질 이름
 * @param level 현재 강화 단계. 인챈트에서는 0
 * @param nextLevel 목표 강화 단계. 인챈트에서는 0
 */
public record CostContext(Player player, ItemStack target, int targetSlot, String group, int level, int nextLevel) {}
