package io.github.lumpq.darkforest.mappings.enchant;

import io.github.lumpq.darkforest.enchant.adapter.EnchantAdapter;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.Objects;

public abstract class PaperEnchantAdapter implements EnchantAdapter {
    private final String minecraftVersion;

    protected PaperEnchantAdapter(String minecraftVersion) {
        this.minecraftVersion = Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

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
