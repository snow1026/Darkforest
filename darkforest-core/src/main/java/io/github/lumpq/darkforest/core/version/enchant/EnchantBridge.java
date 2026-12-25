package io.github.lumpq.darkforest.core.version.enchant;

import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

public interface EnchantBridge {
    Iterable<Enchantment> enchantments();
    Enchantment enchantment(NamespacedKey key);
    NamespacedKey key(Enchantment enchantment);
    boolean canEnchantItem(Enchantment enchantment, ItemStack item);
}
