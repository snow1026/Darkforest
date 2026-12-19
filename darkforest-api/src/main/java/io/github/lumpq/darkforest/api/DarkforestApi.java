package io.github.lumpq.darkforest.api;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enhance.api.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.api.EnhanceStat;
import io.github.lumpq.darkforest.enhance.api.lore.LoreRenderer;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;

/** Stable, engine-independent access to Darkforest features. */
public interface DarkforestApi {
    static Optional<DarkforestApi> find() {
        return Optional.ofNullable(Bukkit.getServicesManager().load(DarkforestApi.class));
    }

    EnhanceAccess enhance();

    EnchantAccess enchant();

    interface EnhanceAccess {
        boolean isActive();

        boolean isEnhanceable(ItemStack item);

        int level(ItemStack item);

        int maxLevel(ItemStack item);

        void setLevel(ItemStack item, int level);

        boolean refreshLore(ItemStack item);

        void registerStat(EnhanceStat stat);

        void registerSkill(EnhanceSkill skill);

        void unregister(EnhanceEffect effect);

        void unregisterAll(Plugin owner);

        Collection<EnhanceStat> stats();

        Collection<EnhanceSkill> skills();

        EnhanceStat stat(String id);

        EnhanceSkill skill(String id);

        void registerCostType(CostType type);

        void unregisterCostType(String id);

        CostType costType(String id);

        Collection<CostType> costTypes();

        boolean costEnabled(CostType type);

        void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function);

        void registerLoreSection(Plugin owner, String name, LoreRenderer.Section section);

        void reloadAll();

        EquipmentSlot naturalSlot(Material material);

        List<io.github.lumpq.darkforest.enhance.api.EnhanceApi.Equipped> equipped(LivingEntity entity);

        void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra);

        void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon);

        io.github.lumpq.darkforest.enhance.api.LaunchInfo launchInfo(Projectile projectile);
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
