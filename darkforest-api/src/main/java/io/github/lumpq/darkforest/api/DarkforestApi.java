package io.github.lumpq.darkforest.api;

import org.bukkit.Bukkit;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;

/** Stable, engine-independent access to Darkforest features. */
public interface DarkforestApi {
    static Optional<DarkforestApi> find() {
        return Optional.ofNullable(Bukkit.getServicesManager().load(DarkforestApi.class));
    }

    ForceAccess force();

    EnchantAccess enchant();

    interface ForceAccess {
        boolean isActive();

        boolean isEnhanceable(ItemStack item);

        int level(ItemStack item);

        int maxLevel(ItemStack item);

        void setLevel(ItemStack item, int level);

        boolean refreshLore(ItemStack item);
    }

    interface EnchantAccess {
        boolean isActive();

        boolean isEnchantable(ItemStack item);

        int capacity(ItemStack item);

        int maxCapacity();

        void setCapacity(ItemStack item, int capacity);

        int rolls(ItemStack item);

        double growthChance(ItemStack item);

        List<LockedEnchantment> locks(ItemStack item);

        boolean isLocked(ItemStack item, Enchantment enchantment);

        RollResult roll(ItemStack item);

        boolean lock(ItemStack item, Enchantment enchantment, boolean permanent);

        boolean unlock(ItemStack item, Enchantment enchantment);

        void clear(ItemStack item);

        void refreshLore(ItemStack item);
    }

    record LockedEnchantment(String key, int level, boolean permanent) {}

    record AppliedEnchantment(String key, Enchantment enchantment, int level) {}

    record RollResult(List<AppliedEnchantment> added, List<AppliedEnchantment> curses, boolean grew, int capacityBefore, int capacityAfter) {
        public RollResult {
            added = List.copyOf(added);
            curses = List.copyOf(curses);
        }
    }
}
