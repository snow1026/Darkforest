package io.github.lumpq.darkforest.integration;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.enhance.api.EnhanceApi;
import io.github.lumpq.darkforest.enhance.api.EnhanceApiEngine;
import io.github.lumpq.darkforest.enhance.api.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.api.EnhanceStat;
import io.github.lumpq.darkforest.enhance.api.LaunchInfo;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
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
import java.util.function.Function;

/** Bridges the stable API contract to the enhancement engine. */
public final class DarkforestApiProvider implements DarkforestApi {
    private final EnhanceAccess enhance = new EnhanceAccess() {
        @Override public boolean isActive() { return EnhanceApiEngine.isActive(); }
        @Override public boolean isEnhanceable(ItemStack item) { return EnhanceApiEngine.isEnhanceable(item); }
        @Override public int level(ItemStack item) { return EnhanceApiEngine.getLevel(item); }
        @Override public int maxLevel(ItemStack item) { return EnhanceApiEngine.maxLevel(item); }
        @Override public void setLevel(ItemStack item, int level) { EnhanceApiEngine.setLevel(item, level); }
        @Override public boolean refreshLore(ItemStack item) { return EnhanceApiEngine.refreshLore(item); }
        @Override public void registerStat(EnhanceStat stat) { EnhanceApiEngine.registerStat(stat); }
        @Override public void registerSkill(EnhanceSkill skill) { EnhanceApiEngine.registerSkill(skill); }
        @Override public void unregister(EnhanceEffect effect) { EnhanceApiEngine.unregister(effect); }
        @Override public void unregisterAll(Plugin owner) { EnhanceApiEngine.unregisterAll(owner); }
        @Override public Collection<EnhanceStat> stats() { return EnhanceApiEngine.stats(); }
        @Override public Collection<EnhanceSkill> skills() { return EnhanceApiEngine.skills(); }
        @Override public EnhanceStat stat(String id) { return EnhanceApiEngine.stat(id); }
        @Override public EnhanceSkill skill(String id) { return EnhanceApiEngine.skill(id); }
        @Override public void registerCostType(CostType type) { EnhanceApiEngine.registerCostType(type); }
        @Override public void unregisterCostType(String id) { EnhanceApiEngine.unregisterCostType(id); }
        @Override public CostType costType(String id) { return EnhanceApiEngine.costType(id); }
        @Override public Collection<CostType> costTypes() { return EnhanceApiEngine.costTypes(); }
        @Override public boolean costEnabled(CostType type) { return EnhanceApiEngine.costEnabled(type); }
        @Override public void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
            EnhanceApiEngine.registerLorePlaceholder(owner, name, function);
        }
        @Override public void registerLoreSection(Plugin owner, String name,
                io.github.lumpq.darkforest.enhance.api.lore.LoreRenderer.Section section) {
            EnhanceApiEngine.registerLoreSection(owner, name, section);
        }
        @Override public void reloadAll() { EnhanceApiEngine.reloadAll(); }
        @Override public EquipmentSlot naturalSlot(Material material) { return EnhanceApiEngine.naturalSlot(material); }
        @Override public List<EnhanceApi.Equipped> equipped(LivingEntity entity) {
            return EnhanceApiEngine.equipped(entity).stream()
                    .map(item -> new EnhanceApi.Equipped(item.slot(), item.item(), EnhanceApiEngine.toApiRule(item.rule()), item.level()))
                    .toList();
        }
        @Override public void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
            EnhanceApiEngine.tagLaunch(arrow, weapon, extra);
        }
        @Override public void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
            EnhanceApiEngine.handleLaunch(arrow, shooter, weapon);
        }
        @Override public LaunchInfo launchInfo(Projectile projectile) { return EnhanceApiEngine.launchInfo(projectile); }
    };

    private final EnchantAccess enchant = new EnchantAccess() {
        @Override public boolean isActive() { return EnchantApiEngine.isActive(); }
        @Override public boolean isEnchantable(ItemStack item) { return EnchantApiEngine.isEnchantable(item); }
        @Override public int capacity(ItemStack item) { return EnchantApiEngine.capacity(item); }
        @Override public int maxCapacity() { return EnchantApiEngine.maxCapacity(); }
        @Override public void setCapacity(ItemStack item, int capacity) { EnchantApiEngine.setCapacity(item, capacity); }
        @Override public int rolls(ItemStack item) { return EnchantApiEngine.rolls(item); }
        @Override public double growthChance(ItemStack item) { return EnchantApiEngine.growthChance(item); }
        @Override public List<LockedEnchantment> locks(ItemStack item) {
            return EnchantApiEngine.locks(item).stream()
                    .map(lock -> new LockedEnchantment(lock.key(), lock.level(), lock.permanent()))
                    .toList();
        }
        @Override public boolean isLocked(ItemStack item, Enchantment enchantment) {
            return EnchantApiEngine.isLocked(item, enchantment);
        }
        @Override public RollResult roll(ItemStack item) {
            Enchant.RollResult result = EnchantApiEngine.roll(item);
            return new RollResult(result.added().stream().map(DarkforestApiProvider::map).toList(),
                    result.curses().stream().map(DarkforestApiProvider::map).toList(), result.grew(),
                    result.capacityBefore(), result.capacityAfter());
        }
        @Override public boolean lock(ItemStack item, Enchantment enchantment, boolean permanent) {
            return EnchantApiEngine.lock(item, enchantment, permanent);
        }
        @Override public boolean unlock(ItemStack item, Enchantment enchantment) {
            return EnchantApiEngine.unlock(item, enchantment);
        }
        @Override public void clear(ItemStack item) { EnchantApiEngine.clear(item); }
        @Override public void refreshLore(ItemStack item) { EnchantApiEngine.refreshLore(item); }
    };

    @Override public EnhanceAccess enhance() { return enhance; }

    @Override public EnchantAccess enchant() { return enchant; }

    private static AppliedEnchantment map(Enchant.Applied applied) {
        return new AppliedEnchantment(applied.key(), applied.enchantment(), applied.level());
    }
}
