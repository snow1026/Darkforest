package io.github.lumpq.darkforest.item.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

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
    ItemStack tridentItem(Trident trident);
    void setTridentItem(Trident trident, ItemStack item);
}
