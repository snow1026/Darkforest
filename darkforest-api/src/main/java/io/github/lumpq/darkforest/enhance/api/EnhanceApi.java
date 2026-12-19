package io.github.lumpq.darkforest.enhance.api;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enhance.api.lore.LoreRenderer;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/** Public enhancement API facade for add-ons. */
@SuppressWarnings("unused")
public final class EnhanceApi {
    /** An equipped enhancement item and its public rule summary. */
    public record Equipped(EquipmentSlot slot, ItemStack item, EnhanceRule rule, int level) {}

    private EnhanceApi() {}

    public static boolean isActive() { return api().isActive(); }
    public static boolean isEnhanceable(ItemStack item) { return api().isEnhanceable(item); }
    public static int getLevel(ItemStack item) { return api().level(item); }
    public static int maxLevel(ItemStack item) { return api().maxLevel(item); }
    public static void setLevel(ItemStack item, int level) { api().setLevel(item, level); }
    public static boolean refreshLore(ItemStack item) { return api().refreshLore(item); }
    public static void registerStat(EnhanceStat stat) { api().registerStat(stat); }
    public static void registerSkill(EnhanceSkill skill) { api().registerSkill(skill); }
    public static void unregister(EnhanceEffect effect) { api().unregister(effect); }
    public static void unregisterAll(Plugin owner) { api().unregisterAll(owner); }
    public static Collection<EnhanceStat> stats() { return api().stats(); }
    public static Collection<EnhanceSkill> skills() { return api().skills(); }
    public static EnhanceStat stat(String id) { return api().stat(id); }
    public static EnhanceSkill skill(String id) { return api().skill(id); }
    public static void registerCostType(CostType type) { api().registerCostType(type); }
    public static void unregisterCostType(String id) { api().unregisterCostType(id); }
    public static CostType costType(String id) { return api().costType(id); }
    public static Collection<CostType> costTypes() { return api().costTypes(); }
    public static boolean costEnabled(CostType type) { return api().costEnabled(type); }

    public static void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
        api().registerLorePlaceholder(owner, name, function);
    }

    public static void registerLoreSection(Plugin owner, String name, LoreRenderer.Section section) {
        api().registerLoreSection(owner, name, section);
    }

    public static void reloadAll() { api().reloadAll(); }
    public static EquipmentSlot naturalSlot(Material material) { return api().naturalSlot(material); }
    public static List<Equipped> equipped(LivingEntity entity) {
        return api().equipped(entity).stream()
                .map(item -> new Equipped(item.slot(), item.item(), item.rule(), item.level()))
                .toList();
    }

    public static void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
        api().tagLaunch(arrow, weapon, extra);
    }

    public static void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
        api().handleLaunch(arrow, shooter, weapon);
    }

    public static LaunchInfo launchInfo(Projectile projectile) { return api().launchInfo(projectile); }

    private static DarkforestApi.EnhanceAccess api() {
        return DarkforestApi.find().orElseThrow(() -> new IllegalStateException("Darkforest API is not registered"))
                .enhance();
    }
}