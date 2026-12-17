package io.github.lumpq.darkforest.enchant.api;

import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.Enchant;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;

/** Public add-on API for Darkforest's random enchantment system. */
public final class EnchantApi {
    private EnchantApi() {}

    public static void init(Plugin plugin) { EnchantApiEngine.init(plugin); }
    public static boolean isActive() { return EnchantApiEngine.isActive(); }
    public static void refreshActive() { EnchantApiEngine.refreshActive(); }
    public static boolean isEnchantable(ItemStack item) { return EnchantApiEngine.isEnchantable(item); }
    public static int capacity(ItemStack item) { return EnchantApiEngine.capacity(item); }
    public static int maxCapacity() { return EnchantApiEngine.maxCapacity(); }
    public static void setCapacity(ItemStack item, int capacity) { EnchantApiEngine.setCapacity(item, capacity); }
    public static int rolls(ItemStack item) { return EnchantApiEngine.rolls(item); }
    public static double growthChance(ItemStack item) { return EnchantApiEngine.growthChance(item); }
    public static List<Enchant.Lock> locks(ItemStack item) { return EnchantApiEngine.locks(item); }
    public static boolean isLocked(ItemStack item, Enchantment enchantment) {
        return EnchantApiEngine.isLocked(item, enchantment);
    }
    public static Enchant.RollResult roll(ItemStack item) { return EnchantApiEngine.roll(item); }
    public static boolean lock(ItemStack item, Enchantment enchantment, boolean permanent) {
        return EnchantApiEngine.lock(item, enchantment, permanent);
    }
    public static boolean unlock(ItemStack item, Enchantment enchantment) {
        return EnchantApiEngine.unlock(item, enchantment);
    }
    public static void clear(ItemStack item) { EnchantApiEngine.clear(item); }
    public static void refreshLore(ItemStack item) { EnchantApiEngine.refreshLore(item); }
    public static void registerCostType(CostType type) { EnchantApiEngine.registerCostType(type); }
    public static void unregisterCostType(String id) { EnchantApiEngine.unregisterCostType(id); }
    public static Collection<CostType> costTypes() { return EnchantApiEngine.costTypes(); }
}
