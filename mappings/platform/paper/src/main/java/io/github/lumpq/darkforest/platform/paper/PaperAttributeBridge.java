package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.attribute.AttributeBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class PaperAttributeBridge implements AttributeBridge {

    @Override
    public Attribute lookup(String name) {
        if (name == null) return null;
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        int dot = normalized.indexOf('.');
        if (dot >= 0 && !normalized.contains(":")) normalized = normalized.substring(dot + 1);
        NamespacedKey key = normalized.contains(":")
                ? NamespacedKey.fromString(normalized) : NamespacedKey.minecraft(normalized);
        if (key == null) return null;
        return Registry.ATTRIBUTE.get(key);
    }

    @Override
    public NamespacedKey key(Attribute attribute) {
        Objects.requireNonNull(attribute, "attribute");
        NamespacedKey key = Registry.ATTRIBUTE.getKey(attribute);
        if (key == null) throw new IllegalArgumentException("Attribute is not registered: " + attribute);
        return key;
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
        instance.addTransientModifier(new AttributeModifier(key, amount, operation, slotGroup));
    }

    @Override
    public List<ModifierEntry> defaultModifiers(ItemStack item, EquipmentSlot slot) {
        List<ModifierEntry> result = new ArrayList<>();
        item.getType().getDefaultAttributeModifiers(slot).forEach((attribute, modifier) ->
                result.add(new ModifierEntry(attribute, modifier)));
        return result;
    }
}
