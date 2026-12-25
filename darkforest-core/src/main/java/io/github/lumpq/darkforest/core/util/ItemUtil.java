package io.github.lumpq.darkforest.core.util;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;

import java.util.*;
import java.util.function.Consumer;

/** 아이템 도구입니다. 새 아이템은 {@link SnowItem}으로 만드세요. */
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

    /** 전달한 아이템을 SnowItem으로 직접 수정 */
    public static void edit(ItemStack item, Consumer<SnowItem> editor) {
        item.setItemMeta(SnowItem.edit(item, editor).getItemMeta());
    }

    public static List<String> lore(ItemMeta meta) {
        return meta == null || !meta.hasLore() ? new ArrayList<>() : new ArrayList<>(DarkforestImpl.get().platform().lore(meta));
    }

    /** lore를 바꾸면서 다른 메타도 함께 수정. 빈 목록이면 lore를 지움 */
    public static void lore(ItemStack item, List<String> lines, Consumer<ItemMeta> editor) {
        edit(item, snow -> {
            if (lines.isEmpty()) snow.clearLore();
            else snow.lore(lines.toArray(String[]::new));
            snow.meta(editor);
        });
    }

    /**
     * 저장해 둔 블록과 같은 줄들이 연속으로 있으면 통째로 제거, 없으면 비어 있지 않은 같은 줄만 제거.
     * stored는 색을 뺀 줄을 줄바꿈으로 이은 문자열
     */
    public static void removeBlock(List<String> lore, String stored) {
        List<String> old = List.of(stored.split("\n", -1));
        List<String> plain = lore.stream().map(io.github.lumpq.darkforest.core.text.Mini::plain).toList();
        int index = Collections.indexOfSubList(plain, old);
        if (index >= 0) {
            lore.subList(index, index + old.size()).clear();
            return;
        }
        Set<String> lines = new HashSet<>(old);
        lines.remove("");
        for (int i = plain.size() - 1; i >= 0; i--) if (lines.contains(plain.get(i))) lore.remove(i);
    }

    @SuppressWarnings("UnstableApiUsage")
    public static boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {
        CustomModelDataComponent component = meta.getCustomModelDataComponent();
        List<Float> stored = component.getFloats();
        return floats.stream().allMatch(value -> stored.stream().anyMatch(other -> Math.abs(other - value) < 1e-4f))
                && new HashSet<>(component.getStrings()).containsAll(strings);
    }
}
