package io.github.lumpq.darkforest.core.util;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

public final class ItemUtil {
    private ItemUtil() {}

    public static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    public static void editMeta(ItemStack item, Consumer<ItemMeta> editor) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;
        editor.accept(meta);
        item.setItemMeta(meta);
    }

    public static <T extends ItemMeta> void editMeta(ItemStack item, Class<T> type, Consumer<T> editor) {
        ItemMeta meta = item.getItemMeta();
        if (!type.isInstance(meta)) return;
        editor.accept(type.cast(meta));
        item.setItemMeta(meta);
    }

    public static byte[] serialize(ItemStack item) {
        return item.serializeAsBytes();
    }

    public static ItemStack deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        return ItemStack.deserializeBytes(bytes);
    }

    public static boolean matchesCustomModelData(ItemMeta meta, List<Float> floats,
                                                  List<String> strings) {
        return DarkforestImpl.get().bridge().items().matchesCustomModelData(meta, floats, strings);
    }

    public static void setCustomModelData(ItemMeta meta, List<Float> floats,
                                          List<String> strings) {
        DarkforestImpl.get().bridge().items().setCustomModelData(meta, floats, strings);
    }

    public static boolean hasItemModel(ItemMeta meta) {
        return DarkforestImpl.get().bridge().items().hasItemModel(meta);
    }

    public static NamespacedKey itemModel(ItemMeta meta) {
        return DarkforestImpl.get().bridge().items().itemModel(meta);
    }

    public static void setItemModel(ItemMeta meta, NamespacedKey model) {
        DarkforestImpl.get().bridge().items().setItemModel(meta, model);
    }

    public static void setGlintOverride(ItemMeta meta, Boolean glint) {
        DarkforestImpl.get().bridge().items().setGlintOverride(meta, glint);
    }

    public static void setHideTooltip(ItemMeta meta, boolean hide) {
        DarkforestImpl.get().bridge().items().setHideTooltip(meta, hide);
    }

    public static ItemStack tridentItem(Trident trident) {
        return DarkforestImpl.get().bridge().items().tridentItem(trident);
    }

    public static void setTridentItem(Trident trident, ItemStack item) {
        DarkforestImpl.get().bridge().items().setTridentItem(trident, item);
    }
}