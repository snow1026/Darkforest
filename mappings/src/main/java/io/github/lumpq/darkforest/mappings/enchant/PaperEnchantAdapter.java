package io.github.lumpq.darkforest.mappings.enchant;

import io.github.lumpq.darkforest.enchant.adapter.EnchantAdapter;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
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
        return Registry.ENCHANTMENT;
    }

    @Override
    public Enchantment enchantment(NamespacedKey key) {
        return Registry.ENCHANTMENT.get(key);
    }

    @Override
    public NamespacedKey key(Enchantment enchantment) {
        Objects.requireNonNull(enchantment, "enchantment");
        try {
            Method method = Registry.class.getMethod("getKey", Object.class);
            Object value = method.invoke(Registry.ENCHANTMENT, enchantment);
            if (value instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        try {
            Object value = enchantment.getClass().getMethod("key").invoke(enchantment);
            if (value instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        try {
            Object value = Class.forName("org.bukkit.Keyed").getMethod("getKey").invoke(enchantment);
            if (value instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        throw new IllegalArgumentException("Enchantment is not registered: " + enchantment);
    }

    @Override
    public boolean canEnchantItem(Enchantment enchantment, ItemStack item) {
        return enchantment.canEnchantItem(item);
    }
}
