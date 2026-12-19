package io.github.lumpq.darkforest.enchant.api;

import io.github.lumpq.darkforest.api.DarkforestApi;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Convenience facade over the stable, engine-independent enchantment API. */
@SuppressWarnings("unused")
public final class EnchantApi {
    private EnchantApi() {}

    public static boolean isActive() { return api().enchant().isActive(); }
    public static boolean isEnchantable(ItemStack item) { return api().enchant().isEnchantable(item); }
    public static int capacity(ItemStack item) { return api().enchant().capacity(item); }
    public static int maxCapacity() { return api().enchant().maxCapacity(); }
    public static void setCapacity(ItemStack item, int capacity) { api().enchant().setCapacity(item, capacity); }
    public static int rolls(ItemStack item) { return api().enchant().rolls(item); }
    public static double growthChance(ItemStack item) { return api().enchant().growthChance(item); }
    public static List<DarkforestApi.LockedEnchantment> locks(ItemStack item) { return api().enchant().locks(item); }
    public static boolean isLocked(ItemStack item, Enchantment enchantment) {
        return api().enchant().isLocked(item, enchantment);
    }
    public static DarkforestApi.RollResult roll(ItemStack item) { return api().enchant().roll(item); }
    public static boolean lock(ItemStack item, Enchantment enchantment, boolean permanent) {
        return api().enchant().lock(item, enchantment, permanent);
    }
    public static boolean unlock(ItemStack item, Enchantment enchantment) {
        return api().enchant().unlock(item, enchantment);
    }
    public static void clear(ItemStack item) { api().enchant().clear(item); }
    public static void refreshLore(ItemStack item) { api().enchant().refreshLore(item); }

    private static DarkforestApi api() {
        return DarkforestApi.find().orElseThrow(() -> new IllegalStateException("Darkforest API is not registered"));
    }
}
