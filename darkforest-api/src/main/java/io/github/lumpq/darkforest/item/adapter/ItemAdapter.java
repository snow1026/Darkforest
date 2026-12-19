package io.github.lumpq.darkforest.item.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

@SuppressWarnings("unused")
public interface ItemAdapter extends VersionedAdapter {
    boolean hasCustomModelData(ItemMeta meta);
    boolean supportsCustomModelDataComponent();
    boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings);
    void setCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings);
    boolean hasItemModel(ItemMeta meta);
    boolean supportsItemModel();
    Object itemModel(ItemMeta meta);
    void setItemModel(ItemMeta meta, Object model);
    void setGlintOverride(ItemMeta meta, Boolean glint);
    /** Sets whether an item's tooltip is hidden. Returns false if the Paper API cannot apply the setting. */
    boolean setHideTooltip(ItemMeta meta, boolean hide);
    ItemStack tridentItem(Trident trident);
    void setTridentItem(Trident trident, ItemStack item);
}
