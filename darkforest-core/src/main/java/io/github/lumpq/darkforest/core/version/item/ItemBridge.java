package io.github.lumpq.darkforest.core.version.item;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** 버전에 따라 바뀔 수 있는 아이템 데이터 접근입니다. */
public interface ItemBridge {
    boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings);
    void setCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings);
    boolean hasItemModel(ItemMeta meta);
    NamespacedKey itemModel(ItemMeta meta);
    void setItemModel(ItemMeta meta, NamespacedKey model);
    void setGlintOverride(ItemMeta meta, Boolean glint);
    void setHideTooltip(ItemMeta meta, boolean hide);
    ItemStack tridentItem(Trident trident);
    void setTridentItem(Trident trident, ItemStack item);
}
