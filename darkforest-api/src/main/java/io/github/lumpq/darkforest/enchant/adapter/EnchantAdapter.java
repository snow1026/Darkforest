package io.github.lumpq.darkforest.enchant.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

public interface EnchantAdapter extends VersionedAdapter {
    Iterable<Enchantment> enchantments();
    Enchantment enchantment(NamespacedKey key);
    NamespacedKey key(Enchantment enchantment);
    boolean canEnchantItem(Enchantment enchantment, ItemStack item);
}
