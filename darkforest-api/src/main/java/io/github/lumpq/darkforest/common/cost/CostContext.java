package io.github.lumpq.darkforest.common.cost;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Context supplied to a custom cost while checking, charging, or refunding it. */
public record CostContext(Player player, ItemStack target, int targetSlot, String group, int level, int nextLevel) {}
