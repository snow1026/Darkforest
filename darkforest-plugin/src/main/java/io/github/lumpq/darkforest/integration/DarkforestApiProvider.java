package io.github.lumpq.darkforest.integration;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.api.EnchantApi;
import io.github.lumpq.darkforest.force.api.ForceApi;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Bridges the stable API contract to the existing engine implementation. */
public final class DarkforestApiProvider implements DarkforestApi {
    private final ForceAccess force = new ForceAccess() {
        @Override public boolean isActive() { return ForceApi.isActive(); }
        @Override public boolean isEnhanceable(ItemStack item) { return ForceApi.isEnhanceable(item); }
        @Override public int level(ItemStack item) { return ForceApi.getLevel(item); }
        @Override public int maxLevel(ItemStack item) { return ForceApi.maxLevel(item); }
        @Override public void setLevel(ItemStack item, int level) { ForceApi.setLevel(item, level); }
        @Override public boolean refreshLore(ItemStack item) { return ForceApi.refreshLore(item); }
    };

    private final EnchantAccess enchant = new EnchantAccess() {
        @Override public boolean isActive() { return EnchantApi.isActive(); }
        @Override public boolean isEnchantable(ItemStack item) { return EnchantApi.isEnchantable(item); }
        @Override public int capacity(ItemStack item) { return EnchantApi.capacity(item); }
        @Override public int maxCapacity() { return EnchantApi.maxCapacity(); }
        @Override public void setCapacity(ItemStack item, int capacity) { EnchantApi.setCapacity(item, capacity); }
        @Override public int rolls(ItemStack item) { return EnchantApi.rolls(item); }
        @Override public double growthChance(ItemStack item) { return EnchantApi.growthChance(item); }
        @Override public List<LockedEnchantment> locks(ItemStack item) {
            return EnchantApi.locks(item).stream()
                    .map(lock -> new LockedEnchantment(lock.key(), lock.level(), lock.permanent()))
                    .toList();
        }
        @Override public boolean isLocked(ItemStack item, Enchantment enchantment) {
            return EnchantApi.isLocked(item, enchantment);
        }
        @Override public RollResult roll(ItemStack item) {
            Enchant.RollResult result = EnchantApi.roll(item);
            return new RollResult(result.added().stream().map(DarkforestApiProvider::map).toList(),
                    result.curses().stream().map(DarkforestApiProvider::map).toList(), result.grew(),
                    result.capacityBefore(), result.capacityAfter());
        }
        @Override public boolean lock(ItemStack item, Enchantment enchantment, boolean permanent) {
            return EnchantApi.lock(item, enchantment, permanent);
        }
        @Override public boolean unlock(ItemStack item, Enchantment enchantment) {
            return EnchantApi.unlock(item, enchantment);
        }
        @Override public void clear(ItemStack item) { EnchantApi.clear(item); }
        @Override public void refreshLore(ItemStack item) { EnchantApi.refreshLore(item); }
    };

    @Override public ForceAccess force() { return force; }

    @Override public EnchantAccess enchant() { return enchant; }

    private static AppliedEnchantment map(Enchant.Applied applied) {
        return new AppliedEnchantment(applied.key(), applied.enchantment(), applied.level());
    }
}
