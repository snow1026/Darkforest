package io.github.lumpq.darkforest.mappings.attribute;

import io.github.lumpq.darkforest.attribute.adapter.AttributeAdapter;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public abstract class PaperAttributeAdapter implements AttributeAdapter {
    private final String minecraftVersion;

    protected PaperAttributeAdapter(String minecraftVersion) {
        this.minecraftVersion = Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public Attribute lookup(String name) {
        if (name == null) return null;
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        int dot = normalized.indexOf('.');
        if (dot >= 0 && !normalized.contains(":")) normalized = normalized.substring(dot + 1);
        NamespacedKey key = normalized.contains(":")
                ? NamespacedKey.fromString(normalized) : NamespacedKey.minecraft(normalized);
        if (key == null) return null;
        try {
            Method get = Registry.class.getMethod("get", NamespacedKey.class);
            return (Attribute) get.invoke(Registry.ATTRIBUTE, key);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    @Override
    public NamespacedKey key(Attribute attribute) {
        Objects.requireNonNull(attribute, "attribute");
        try {
            Method getKey = Registry.class.getMethod("getKey", Object.class);
            Object value = getKey.invoke(Registry.ATTRIBUTE, attribute);
            if (value instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        try {
            Object value = attribute.getClass().getMethod("key").invoke(attribute);
            if (value instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        throw new IllegalArgumentException("Attribute is not registered: " + attribute);
    }

    @Override
    public void setModifier(AttributeInstance instance, NamespacedKey key, AttributeModifier.Operation operation,
                            double amount, EquipmentSlotGroup slotGroup) {
        AttributeModifier existing = instance.getModifiers().stream()
                .filter(modifier -> modifier.getKey().equals(key)).findFirst().orElse(null);
        if (amount == 0) {
            if (existing != null) instance.removeModifier(existing);
            return;
        }
        if (existing != null) {
            if (existing.getOperation() == operation && Math.abs(existing.getAmount() - amount) < 1e-9) return;
            instance.removeModifier(existing);
        }
        instance.addModifier(new AttributeModifier(key, amount, operation, slotGroup));
    }

    @Override
    public List<ModifierEntry> defaultModifiers(ItemStack item, EquipmentSlot slot) {
        try {
            Object itemType = org.bukkit.Material.class.getMethod("asItemType").invoke(item.getType());
            Method method = itemType.getClass().getMethod("getDefaultAttributeModifiers", EquipmentSlot.class);
            Object modifiers = method.invoke(itemType, slot);
            Object entries = modifiers.getClass().getMethod("entries").invoke(modifiers);
            if (entries instanceof Collection<?> collection) {
                List<ModifierEntry> result = new ArrayList<>(collection.size());
                for (Object value : collection) {
                    if (value instanceof java.util.Map.Entry<?, ?> entry
                            && entry.getKey() instanceof Attribute attribute
                            && entry.getValue() instanceof AttributeModifier modifier) {
                        result.add(new ModifierEntry(attribute, modifier));
                    }
                }
                return result;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return List.of();
    }
}
