package io.github.lumpq.darkforest.force.api;

import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.lore.LoreContext;
import io.github.lumpq.darkforest.force.lore.LoreRenderer;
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

/** Public add-on API for Darkforest's enhancement system. */
public final class ForceApi {
    /** 장착 중인 강화 장비 한 칸 */
    public record Equipped(EquipmentSlot slot, ItemStack item, ForceConfig.Rule rule, int level) {}

    private ForceApi() {}

    public static void init(Plugin plugin) { ForceApiEngine.init(plugin); }
    public static boolean isActive() { return ForceApiEngine.isActive(); }
    public static void refreshActive() { ForceApiEngine.refreshActive(); }
    public static void shutdown() { ForceApiEngine.shutdown(); }

    public static boolean isEnhanceable(ItemStack item) { return ForceApiEngine.isEnhanceable(item); }
    public static int getLevel(ItemStack item) { return ForceApiEngine.getLevel(item); }
    public static void setLevel(ItemStack item, int level) { ForceApiEngine.setLevel(item, level); }
    public static int maxLevel(ItemStack item) { return ForceApiEngine.maxLevel(item); }

    public static void registerStat(ForceStat stat) { ForceApiEngine.registerStat(stat); }
    public static void registerSkill(ForceSkill skill) { ForceApiEngine.registerSkill(skill); }
    public static void unregister(ForceEffect effect) { ForceApiEngine.unregister(effect); }
    public static void unregisterAll(Plugin owner) { ForceApiEngine.unregisterAll(owner); }
    public static Collection<ForceStat> stats() { return ForceApiEngine.stats(); }
    public static Collection<ForceSkill> skills() { return ForceApiEngine.skills(); }
    public static ForceStat stat(String id) { return ForceApiEngine.stat(id); }
    public static ForceSkill skill(String id) { return ForceApiEngine.skill(id); }

    public static void registerCostType(CostType type) { ForceApiEngine.registerCostType(type); }
    public static void unregisterCostType(String id) { ForceApiEngine.unregisterCostType(id); }
    public static CostType costType(String id) { return ForceApiEngine.costType(id); }
    public static Collection<CostType> costTypes() { return ForceApiEngine.costTypes(); }
    public static boolean costEnabled(CostType type) { return ForceApiEngine.costEnabled(type); }

    public static void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
        ForceApiEngine.registerLorePlaceholder(owner, name, function);
    }

    public static void registerLoreSection(Plugin owner, String name, LoreRenderer.Section section) {
        ForceApiEngine.registerLoreSection(owner, name, section);
    }

    public static boolean refreshLore(ItemStack item) { return ForceApiEngine.refreshLore(item); }
    public static void reloadAll() { ForceApiEngine.reloadAll(); }
    public static EquipmentSlot naturalSlot(Material material) { return ForceApiEngine.naturalSlot(material); }

    public static List<Equipped> equipped(LivingEntity entity) {
        return ForceApiEngine.equipped(entity).stream()
                .map(item -> new Equipped(item.slot(), item.item(), item.rule(), item.level()))
                .toList();
    }

    public static void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
        ForceApiEngine.tagLaunch(arrow, weapon, extra);
    }

    public static void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
        ForceApiEngine.handleLaunch(arrow, shooter, weapon);
    }

    public static LaunchInfo launchInfo(Projectile projectile) { return ForceApiEngine.launchInfo(projectile); }
}
