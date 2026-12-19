package io.github.lumpq.darkforest.util;

import io.github.lumpq.darkforest.adapter.PaperAdapters;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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

    public static byte[] serialize(ItemStack item) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BukkitObjectOutputStream output = new BukkitObjectOutputStream(bytes)) {
            output.writeObject(item);
        }
        return bytes.toByteArray();
    }

    public static ItemStack deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        try (BukkitObjectInputStream input = new BukkitObjectInputStream(new ByteArrayInputStream(bytes))) {
            return (ItemStack) input.readObject();
        }
    }

    public static boolean supportsCustomModelDataComponent() {
        return PaperAdapters.current().item().supportsCustomModelDataComponent();
    }

    public static boolean matchesCustomModelData(ItemMeta meta, java.util.List<Float> floats,
                                                  java.util.List<String> strings) {
        return PaperAdapters.current().item().matchesCustomModelData(meta, floats, strings);
    }

    public static void setCustomModelData(ItemMeta meta, java.util.List<Float> floats,
                                          java.util.List<String> strings) {
        PaperAdapters.current().item().setCustomModelData(meta, floats, strings);
    }

    public static boolean hasItemModel(ItemMeta meta) {
        return PaperAdapters.current().item().hasItemModel(meta);
    }

    public static boolean supportsItemModel() {
        return PaperAdapters.current().item().supportsItemModel();
    }

    public static Object itemModel(ItemMeta meta) {
        return PaperAdapters.current().item().itemModel(meta);
    }

    public static void setItemModel(ItemMeta meta, Object model) {
        PaperAdapters.current().item().setItemModel(meta, model);
    }

    public static void setGlintOverride(ItemMeta meta, Boolean glint) {
        PaperAdapters.current().item().setGlintOverride(meta, glint);
    }

    public static ItemStack tridentItem(org.bukkit.entity.Trident trident) {
        return PaperAdapters.current().item().tridentItem(trident);
    }

    public static void setTridentItem(org.bukkit.entity.Trident trident, ItemStack item) {
        PaperAdapters.current().item().setTridentItem(trident, item);
    }
}