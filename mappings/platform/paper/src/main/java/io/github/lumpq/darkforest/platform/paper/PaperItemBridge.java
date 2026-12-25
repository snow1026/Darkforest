package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.item.ItemBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.HashSet;
import java.util.List;

public final class PaperItemBridge implements ItemBridge {
    @Override
    public boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        List<Float> stored = component.getFloats();
        return floats.stream().allMatch(value -> stored.stream().anyMatch(other -> Math.abs(other - value) < 1e-4f))
                && new HashSet<>(component.getStrings()).containsAll(strings);
    }

    @Override
    public void setCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        component.setFloats(floats);
        component.setStrings(strings);
        meta.setCustomModelDataComponent(component);
    }

    @Override public boolean hasItemModel(ItemMeta meta) { return meta.hasItemModel(); }
    @Override public NamespacedKey itemModel(ItemMeta meta) { return meta.getItemModel(); }
    @Override public void setItemModel(ItemMeta meta, NamespacedKey model) { meta.setItemModel(model); }
    @Override public void setGlintOverride(ItemMeta meta, Boolean glint) { meta.setEnchantmentGlintOverride(glint); }
    @Override public void setHideTooltip(ItemMeta meta, boolean hide) { meta.setHideTooltip(hide); }
    @Override public ItemStack tridentItem(Trident trident) { return trident.getItemStack(); }
    @Override public void setTridentItem(Trident trident, ItemStack item) { trident.setItemStack(item); }
}
