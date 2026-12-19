package io.github.lumpq.darkforest.mappings.item;

import io.github.lumpq.darkforest.item.adapter.ItemAdapter;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class PaperItemAdapter implements ItemAdapter {
    private final String minecraftVersion;

    protected PaperItemAdapter(String minecraftVersion) {
        this.minecraftVersion = java.util.Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public boolean hasCustomModelData(ItemMeta meta) {
        Object value = invokeMeta(meta, "hasCustomModelDataComponent");
        if (value instanceof Boolean result) return result;
        return Boolean.TRUE.equals(invokeMeta(meta, "hasCustomModelData"));
    }

    @Override
    public boolean supportsCustomModelDataComponent() {
        return hasMethod("getCustomModelDataComponent");
    }

    @Override
    public boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {
        try {
            Method getter = ItemMeta.class.getMethod("getCustomModelDataComponent");
            Object component = getter.invoke(meta);
            Class<?> type = getter.getReturnType();
            List<?> storedFloats = (List<?>) type.getMethod("getFloats").invoke(component);
            List<?> storedStrings = (List<?>) type.getMethod("getStrings").invoke(component);
            Set<String> storedStringSet = new HashSet<>();
            for (Object value : storedStrings) {
                if (value instanceof String string) storedStringSet.add(string);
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

    @Override
    public void setCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {
        try {
            Method getter = ItemMeta.class.getMethod("getCustomModelDataComponent");
            Object component = getter.invoke(meta);
            Class<?> type = getter.getReturnType();
            type.getMethod("setFloats", List.class).invoke(component, floats);
            type.getMethod("setStrings", List.class).invoke(component, strings);
            ItemMeta.class.getMethod("setCustomModelDataComponent", type).invoke(meta, component);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            if (floats.size() == 1 && strings.isEmpty()) setLegacyCustomModelData(meta, floats.getFirst().intValue());
        }
    }

    @Override
    public boolean hasItemModel(ItemMeta meta) {
        return Boolean.TRUE.equals(invokeMeta(meta, "hasItemModel"));
    }

    @Override
    public boolean supportsItemModel() {
        return hasMethod("getItemModel");
    }

    @Override
    public Object itemModel(ItemMeta meta) {
        return invokeMeta(meta, "getItemModel");
    }

    @Override
    public void setItemModel(ItemMeta meta, Object model) {
        try {
            Method method = java.util.Arrays.stream(ItemMeta.class.getMethods())
                    .filter(candidate -> candidate.getName().equals("setItemModel")
                            && candidate.getParameterCount() == 1
                            && candidate.getParameterTypes()[0].isInstance(model))
                    .findFirst().orElse(null);
            if (method != null) method.invoke(meta, model);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    @Override
    public void setGlintOverride(ItemMeta meta, Boolean glint) {
        try {
            meta.getClass().getMethod("setEnchantmentGlintOverride", Boolean.class).invoke(meta, glint);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            if (Boolean.TRUE.equals(glint)) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
        }
    }

    @Override
    public boolean setHideTooltip(ItemMeta meta, boolean hide) {
        try {
            ItemMeta.class.getMethod("setHideTooltip", boolean.class).invoke(meta, hide);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    @Override
    public ItemStack tridentItem(Trident trident) {
        Object value = invoke(trident, "getItemStack");
        return value instanceof ItemStack item ? item : new ItemStack(Material.TRIDENT);
    }

    @Override
    public void setTridentItem(Trident trident, ItemStack item) {
        try {
            trident.getClass().getMethod("setItemStack", ItemStack.class).invoke(trident, item);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }

    private static boolean hasMethod(String name) {
        try {
            ItemMeta.class.getMethod(name);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static Object invoke(Object target, String name) {
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static Object invokeMeta(ItemMeta meta, String name) {
        return invoke(meta, name);
    }

    private static void setLegacyCustomModelData(ItemMeta meta, int value) {
        try {
            ItemMeta.class.getMethod("setCustomModelData", Integer.class).invoke(meta, value);
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
    }
}
