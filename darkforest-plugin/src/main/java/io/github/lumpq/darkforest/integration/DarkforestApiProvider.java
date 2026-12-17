package io.github.lumpq.darkforest.integration;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.force.api.ForceEffect;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.ForceStat;
import io.github.lumpq.darkforest.force.api.LaunchInfo;
import io.github.lumpq.darkforest.force.lore.LoreContext;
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

/** Bridges the stable API contract to the existing engine implementation. */
public final class DarkforestApiProvider implements DarkforestApi {
    private final ForceAccess force = new ForceAccess() {
        @Override public boolean isActive() { return ForceApiEngine.isActive(); }
        @Override public boolean isEnhanceable(ItemStack item) { return ForceApiEngine.isEnhanceable(item); }
        @Override public int level(ItemStack item) { return ForceApiEngine.getLevel(item); }
        @Override public int maxLevel(ItemStack item) { return ForceApiEngine.maxLevel(item); }
        @Override public void setLevel(ItemStack item, int level) { ForceApiEngine.setLevel(item, level); }
        @Override public boolean refreshLore(ItemStack item) { return ForceApiEngine.refreshLore(item); }
        @Override public void registerStat(ForceStat stat) { ForceApiEngine.registerStat(stat); }
        @Override public void registerSkill(ForceSkill skill) { ForceApiEngine.registerSkill(skill); }
        @Override public void unregister(ForceEffect effect) { ForceApiEngine.unregister(effect); }
        @Override public void unregisterAll(Plugin owner) { ForceApiEngine.unregisterAll(owner); }
        @Override public Collection<ForceStat> stats() { return ForceApiEngine.stats(); }
        @Override public Collection<ForceSkill> skills() { return ForceApiEngine.skills(); }
        @Override public ForceStat stat(String id) { return ForceApiEngine.stat(id); }
        @Override public ForceSkill skill(String id) { return ForceApiEngine.skill(id); }
        @Override public void registerCostType(CostType type) { ForceApiEngine.registerCostType(type); }
        @Override public void unregisterCostType(String id) { ForceApiEngine.unregisterCostType(id); }
        @Override public CostType costType(String id) { return ForceApiEngine.costType(id); }
        @Override public Collection<CostType> costTypes() { return ForceApiEngine.costTypes(); }
        @Override public boolean costEnabled(CostType type) { return ForceApiEngine.costEnabled(type); }
        @Override public void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
            ForceApiEngine.registerLorePlaceholder(owner, name, function);
        }
        @Override public void registerLoreSection(Plugin owner, String name,
                io.github.lumpq.darkforest.force.api.lore.LoreRenderer.Section section) {
            ForceApiEngine.registerLoreSection(owner, name, section);
        }
        @Override public void reloadAll() { ForceApiEngine.reloadAll(); }
        @Override public EquipmentSlot naturalSlot(Material material) { return ForceApiEngine.naturalSlot(material); }
        @Override public List<ForceApi.Equipped> equipped(LivingEntity entity) {
            return ForceApiEngine.equipped(entity).stream()
                    .map(item -> new ForceApi.Equipped(item.slot(), item.item(), ForceApiEngine.toApiRule(item.rule()), item.level()))
                    .toList();
        }
        @Override public void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
            ForceApiEngine.tagLaunch(arrow, weapon, extra);
        }
        @Override public void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
            ForceApiEngine.handleLaunch(arrow, shooter, weapon);
        }
        @Override public LaunchInfo launchInfo(Projectile projectile) { return ForceApiEngine.launchInfo(projectile); }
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

    @Override public ForceAccess force() { return force; }

    @Override public EnchantAccess enchant() { return enchant; }

    private static AppliedEnchantment map(Enchant.Applied applied) {
        return new AppliedEnchantment(applied.key(), applied.enchantment(), applied.level());
    }
}
