package io.github.lumpq.darkforest.common.cost;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * 비용 확인/차감 시 전달되는 정보.
 * targetSlot 은 강화/인챈트 중인 아이템의 인벤토리 위치(비용으로 소모되면 안 됨),
 * group 은 강화 그룹 이름(force) 또는 아이템 재질 이름(enchant),
 * level / nextLevel 은 강화 단계 (enchant 에서는 사용하지 않아 0)
 */
public record CostContext(Player player, ItemStack target, int targetSlot, String group, int level, int nextLevel) {}
