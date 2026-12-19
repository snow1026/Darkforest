package io.github.lumpq.darkforest.attribute.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;

import java.util.List;

public interface AttributeAdapter extends VersionedAdapter {
    record ModifierEntry(Attribute attribute, AttributeModifier modifier) {}
    Attribute lookup(String name);
    NamespacedKey key(Attribute attribute);
    void setModifier(AttributeInstance instance, NamespacedKey key, AttributeModifier.Operation operation,
                     double amount, EquipmentSlotGroup slotGroup);
    List<ModifierEntry> defaultModifiers(org.bukkit.inventory.ItemStack item,
                                         org.bukkit.inventory.EquipmentSlot slot);
}