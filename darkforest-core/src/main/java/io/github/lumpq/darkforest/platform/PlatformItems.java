package io.github.lumpq.darkforest.platform;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

public final class PlatformItems {
    private PlatformItems() {}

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

    public static boolean hasCustomModelData(ItemMeta meta) {
        Object value = invokeMeta(meta, "hasCustomModelDataComponent");
        if (value instanceof Boolean result) return result;
        return Boolean.TRUE.equals(invokeMeta(meta, "hasCustomModelData"));
    }

    public static boolean supportsCustomModelDataComponent() {
        try {
            ItemMeta.class.getMethod("getCustomModelDataComponent");
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    public static boolean matchesCustomModelData(ItemMeta meta, java.util.List<Float> floats,
                                                  java.util.List<String> strings) {
        try {
            Method getter = ItemMeta.class.getMethod("getCustomModelDataComponent");
            Object component = getter.invoke(meta);
            Class<?> type = getter.getReturnType();
            java.util.List<?> storedFloats = (java.util.List<?>) type.getMethod("getFloats").invoke(component);
            java.util.List<?> storedStrings = (java.util.List<?>) type.getMethod("getStrings").invoke(component);
            Set<String> storedStringSet = new HashSet<>();
            for (Object storedString : storedStrings) {
                if (storedString instanceof String string) storedStringSet.add(string);
            }
            return floats.stream().allMatch(value -> storedFloats.stream()
                            .filter(Number.class::isInstance).map(Number.class::cast)
                            .anyMatch(stored -> Math.abs(stored.floatValue() - value) < 1e-4f))
                    && storedStringSet.containsAll(strings);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            Object hasData = invokeMeta(meta, "hasCustomModelData");
            Object data = invokeMeta(meta, "getCustomModelData");
            return floats.size() == 1 && strings.isEmpty() && Boolean.TRUE.equals(hasData)
                    && data instanceof Number number
                    && Math.abs(number.doubleValue() - floats.getFirst().intValue()) < 1e-4;
        }
    }

    public static void setCustomModelData(ItemMeta meta, java.util.List<Float> floats,
                                          java.util.List<String> strings) {
        try {
            Method getter = ItemMeta.class.getMethod("getCustomModelDataComponent");
            Object component = getter.invoke(meta);
            Class<?> type = getter.getReturnType();
            Method setFloats = type.getMethod("setFloats", java.util.List.class);
            Method setStrings = type.getMethod("setStrings", java.util.List.class);
            setFloats.invoke(component, floats);
            setStrings.invoke(component, strings);
            ItemMeta.class.getMethod("setCustomModelDataComponent", type).invoke(meta, component);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            if (floats.size() == 1 && strings.isEmpty()) {
                setLegacyCustomModelData(meta, floats.getFirst().intValue());
            }
        }
    }

    public static boolean hasItemModel(ItemMeta meta) {
        Object value = invokeMeta(meta, "hasItemModel");
        return value instanceof Boolean result && result;
    }

    public static boolean supportsItemModel() {
        try {
            ItemMeta.class.getMethod("getItemModel");
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    public static Object itemModel(ItemMeta meta) {
        return invokeMeta(meta, "getItemModel");
    }

    public static void setItemModel(ItemMeta meta, Object model) {
        try {
            Method method = java.util.Arrays.stream(ItemMeta.class.getMethods())
                    .filter(candidate -> candidate.getName().equals("setItemModel")
                            && candidate.getParameterCount() == 1
                            && candidate.getParameterTypes()[0].isInstance(model))
                    .findFirst().orElse(null);
            if (method != null) method.invoke(meta, model);
        } catch (ReflectiveOperationException | LinkageError ignored) { }
    }

    public static void setGlintOverride(ItemMeta meta, Boolean glint) {
        try {
            meta.getClass().getMethod("setEnchantmentGlintOverride", Boolean.class).invoke(meta, glint);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            if (Boolean.TRUE.equals(glint)) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
        }
    }

    public static ItemStack tridentItem(org.bukkit.entity.Trident trident) {
        Object value = invoke(trident);
        return value instanceof ItemStack item ? item : new ItemStack(Material.TRIDENT);
    }

    public static void setTridentItem(org.bukkit.entity.Trident trident, ItemStack item) {
        try {
            trident.getClass().getMethod("setItemStack", ItemStack.class).invoke(trident, item);
        } catch (ReflectiveOperationException | LinkageError ignored) { }
    }

    private static Object invoke(Object target) {
        try {
            return target.getClass().getMethod("getItemStack").invoke(target);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static Object invokeMeta(ItemMeta meta, String name) {
        try {
            return ItemMeta.class.getMethod(name).invoke(meta);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static void setLegacyCustomModelData(ItemMeta meta, int value) {
        try {
            ItemMeta.class.getMethod("setCustomModelData", Integer.class).invoke(meta, value);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }
}
