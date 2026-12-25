package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;
import java.util.Map;

/** Parsed effect settings for one item group. */
public record Binding(String group, boolean enabled, int minLevel, Curve curve,
                      List<EquipmentSlot> slots, Object settings,
                      Map<String, Object> params, LoreSpec lore) {
    public int minLevelFor(int itemMax) { return minLevel < 0 ? itemMax : minLevel; }

    public boolean allows(EquipmentSlot slot, Material material) {
        return slots.isEmpty() ? slot == naturalSlot(material) : slots.contains(slot);
    }

    /** 아이템의 기본 장착 위치. 무기와 도구는 주로 쓰는 손 */
    public static EquipmentSlot naturalSlot(Material material) {
        String name = material.name();
        if (name.endsWith("_HELMET")) return EquipmentSlot.HEAD;
        if (name.endsWith("_CHESTPLATE") || name.equals("ELYTRA")) return EquipmentSlot.CHEST;
        if (name.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        if (name.endsWith("_BOOTS")) return EquipmentSlot.FEET;
        if (name.endsWith("_HORSE_ARMOR") || name.endsWith("_NAUTILUS_ARMOR")) return EquipmentSlot.BODY;
        return EquipmentSlot.HAND;
    }
}
