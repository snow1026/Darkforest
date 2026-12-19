package io.github.lumpq.darkforest.enhance.api;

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
        return slots.isEmpty() ? slot == EnhanceRuntime.current().naturalSlot(material) : slots.contains(slot);
    }
}
