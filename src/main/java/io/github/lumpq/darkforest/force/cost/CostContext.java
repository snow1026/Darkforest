package io.github.lumpq.darkforest.force.cost;

import io.github.lumpq.darkforest.force.ForceConfig;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 비용 확인/차감 시 전달되는 정보. targetSlot 은 강화 중인 아이템의 인벤토리 위치(비용으로 소모되면 안 됨) */
public record CostContext(Player player, ItemStack target, int targetSlot, ForceConfig.Rule rule, int level, int nextLevel) {}

