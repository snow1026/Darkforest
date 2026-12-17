package io.github.lumpq.darkforest.avatar;

import io.github.lumpq.darkforest.platform.PlatformItems;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jspecify.annotations.NonNull;

import java.util.UUID;

/**
 * 아바타 인벤토리 GUI (45칸). 아바타 1개당 하나를 모든 구경꾼이 함께 사용합니다(복사 방지).
 *   0 잠금 | 1 머리 | 2 잠금 | 3 헬멧 4 흉갑 5 레깅스 6 부츠 | 7 잠금 | 8 왼손
 *   9~35 인벤토리 | 36~44 핫바
 */
public final class AvatarMenu implements InventoryHolder {
    public static final int SIZE = 45;

    final UUID owner;
    final UUID viewer;
    final Inventory inventory;
    boolean closed;

    AvatarMenu(AvatarData data, AvatarSettings settings, UUID viewer) {
        this.owner = data.owner();
        this.viewer = viewer;
        this.inventory = PlatformText.createInventory(this, SIZE, Component.text(data.name + " 의 인벤토리"));
        if (settings.filler()) {
            ItemStack pane = named(new ItemStack(Material.GRAY_STAINED_GLASS_PANE));
            for (int slot : new int[]{0, 1, 2, 7}) inventory.setItem(slot, pane);
        }
        if (settings.showHead()) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(data.owner()));
                PlatformText.displayName(meta, Component.text(data.name));
                head.setItemMeta(meta);
            }
            inventory.setItem(1, head);
        }
        for (int slot = 0; slot < SIZE; slot++) {
            int index = dataIndex(slot);
            if (index >= 0) inventory.setItem(slot, data.item(index));
        }
    }

    /** GUI 내용을 저장 데이터로 복사 */
    void copyTo(AvatarData data) {
        for (int slot = 0; slot < SIZE; slot++) {
            int index = dataIndex(slot);
            if (index < 0) continue;
            ItemStack item = inventory.getItem(slot);
            data.stacks[index] = PlatformItems.isEmpty(item) ? null : item.clone();
        }
    }

    static int dataIndex(int slot) {
        if (slot >= 3 && slot <= 6) return AvatarData.HELMET + (slot - 3);
        if (slot == 8) return AvatarData.OFFHAND;
        if (slot >= 9 && slot <= 35) return slot;
        if (slot >= 36 && slot <= 44) return slot - 36;
        return -1;
    }

    static boolean isArmorSlot(int slot) {
        return slot >= 3 && slot <= 6;
    }

    static EquipmentSlot armorType(int slot) {
        return switch (slot) {
            case 3 -> EquipmentSlot.HEAD;
            case 4 -> EquipmentSlot.CHEST;
            case 5 -> EquipmentSlot.LEGS;
            case 6 -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private static ItemStack named(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        PlatformText.displayName(meta, Component.text(" "));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public @NonNull Inventory getInventory() {
        return inventory;
    }
}
