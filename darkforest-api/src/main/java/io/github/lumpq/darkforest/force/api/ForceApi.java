package io.github.lumpq.darkforest.force.api;

import io.github.lumpq.darkforest.api.DarkforestApi;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.force.api.lore.LoreRenderer;
import io.github.lumpq.darkforest.force.lore.LoreContext;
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

/** Convenience facade over the stable, engine-independent force API. */
@SuppressWarnings("unused")
public final class ForceApi {
    /** An equipped enhancement item and its public rule summary. */
    public record Equipped(EquipmentSlot slot, ItemStack item, ForceRule rule, int level) {}
    private ForceApi() {}

    public static boolean isActive() { return api().force().isActive(); }
    public static boolean isEnhanceable(ItemStack item) { return api().force().isEnhanceable(item); }
    public static int getLevel(ItemStack item) { return api().force().level(item); }
    public static int maxLevel(ItemStack item) { return api().force().maxLevel(item); }
    public static void setLevel(ItemStack item, int level) { api().force().setLevel(item, level); }
    public static boolean refreshLore(ItemStack item) { return api().force().refreshLore(item); }
    public static void registerStat(ForceStat stat) { api().force().registerStat(stat); }
    public static void registerSkill(ForceSkill skill) { api().force().registerSkill(skill); }
    public static void unregister(ForceEffect effect) { api().force().unregister(effect); }
    public static void unregisterAll(Plugin owner) { api().force().unregisterAll(owner); }
    public static Collection<ForceStat> stats() { return api().force().stats(); }
    public static Collection<ForceSkill> skills() { return api().force().skills(); }
    public static ForceStat stat(String id) { return api().force().stat(id); }
    public static ForceSkill skill(String id) { return api().force().skill(id); }
    public static void registerCostType(CostType type) { api().force().registerCostType(type); }
    public static void unregisterCostType(String id) { api().force().unregisterCostType(id); }
    public static CostType costType(String id) { return api().force().costType(id); }
    public static Collection<CostType> costTypes() { return api().force().costTypes(); }
    public static boolean costEnabled(CostType type) { return api().force().costEnabled(type); }
    public static void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
        api().force().registerLorePlaceholder(owner, name, function);
    }
    public static void registerLoreSection(Plugin owner, String name, LoreRenderer.Section section) {
        api().force().registerLoreSection(owner, name, section);
    }
    public static void reloadAll() { api().force().reloadAll(); }
    public static EquipmentSlot naturalSlot(Material material) { return api().force().naturalSlot(material); }
    public static List<Equipped> equipped(LivingEntity entity) { return api().force().equipped(entity); }
    public static void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
        api().force().tagLaunch(arrow, weapon, extra);
    }
    public static void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
        api().force().handleLaunch(arrow, shooter, weapon);
    }
    public static LaunchInfo launchInfo(Projectile projectile) { return api().force().launchInfo(projectile); }

    private static DarkforestApi api() {
        return DarkforestApi.find().orElseThrow(() -> new IllegalStateException("Darkforest API is not registered"));
    }
}
