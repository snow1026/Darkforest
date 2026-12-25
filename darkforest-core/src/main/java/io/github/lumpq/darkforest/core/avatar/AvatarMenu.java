package io.github.lumpq.darkforest.core.avatar;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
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

    /** @param textured 배경 그림을 볼 수 있는 사람이면 유리판 대신 보이지 않는 아이템으로 잠금 칸을 채움 */
    AvatarMenu(AvatarData data, AvatarSettings settings, UUID viewer, String title, boolean textured) {
        this.owner = data.owner();
        this.viewer = viewer;
        this.inventory = DarkforestImpl.get().platform().inventory(this, SIZE, title);
        if (settings.filler()) {
            Material found = Material.matchMaterial(settings.fillerMaterial());
            ItemStack pane = SnowItem.of(found == null || found.isAir() || !found.isItem() ? Material.GRAY_STAINED_GLASS_PANE : found).name(" ").hideTooltip().build();
            if (textured) ItemUtil.editMeta(pane, meta -> meta.setItemModel(NamespacedKey.minecraft("air")));
            for (int slot : new int[]{0, 1, 2, 7}) inventory.setItem(slot, pane);
        }
        if (settings.showHead()) head(data, data.skinUrl);
        for (int slot = 0; slot < SIZE; slot++) {
            int index = dataIndex(slot);
            if (index >= 0) inventory.setItem(slot, data.item(index));
        }
    }

    /** @param skin 머리에 입힐 스킨 주소. 없으면 주인의 원래 스킨 */
    void head(AvatarData data, String skin) {
        SnowItem item = SnowItem.of(Material.PLAYER_HEAD);
        if (skin == null || skin.isBlank()) item.skullOwner(Bukkit.getOfflinePlayer(data.owner()));
        else item.skullTexture(skin);
        inventory.setItem(1, item.name(Mini.escape(data.name)).build());
    }

    /** GUI 내용을 저장 데이터로 복사 */
    void copyTo(AvatarData data) {
        for (int slot = 0; slot < SIZE; slot++) {
            int index = dataIndex(slot);
            if (index < 0) continue;
            ItemStack item = inventory.getItem(slot);
            data.stacks[index] = ItemUtil.isEmpty(item) ? null : item.clone();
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

    @Override
    public @NonNull Inventory getInventory() {
        return inventory;
    }
}
