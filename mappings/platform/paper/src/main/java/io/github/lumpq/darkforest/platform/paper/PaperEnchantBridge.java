package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.enchant.EnchantBridge;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.Objects;

public final class PaperEnchantBridge implements EnchantBridge {

    @Override
    public Iterable<Enchantment> enchantments() {
        return enchantmentRegistry();
    }

    @Override
    public Enchantment enchantment(NamespacedKey key) {
        return enchantmentRegistry().get(key);
    }

    @Override
    public NamespacedKey key(Enchantment enchantment) {
        Objects.requireNonNull(enchantment, "enchantment");
        NamespacedKey key = enchantmentRegistry().getKey(enchantment);
        if (key == null) throw new IllegalArgumentException("Enchantment is not registered: " + enchantment);
        return key;
    }

    @Override
    public boolean canEnchantItem(Enchantment enchantment, ItemStack item) {
        return enchantment.canEnchantItem(item);
    }

    private static Registry<Enchantment> enchantmentRegistry() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
    }
}
