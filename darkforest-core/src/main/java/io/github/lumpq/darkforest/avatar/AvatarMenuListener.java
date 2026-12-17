package io.github.lumpq.darkforest.avatar;

import io.github.lumpq.darkforest.platform.PlatformItems;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.EnumSet;
import java.util.Set;

/** 아바타 인벤토리 GUI 의 클릭 규칙. 허용 목록에 없는 동작은 모두 막습니다(복사 방지). */
@SuppressWarnings({"UnstableApiUsage"})
public final class AvatarMenuListener implements Listener {
    private static final Set<InventoryAction> ALLOWED = EnumSet.of(
            InventoryAction.PICKUP_ALL, InventoryAction.PICKUP_HALF, InventoryAction.PICKUP_SOME,
            InventoryAction.PICKUP_ONE, InventoryAction.PLACE_ALL, InventoryAction.PLACE_SOME,
            InventoryAction.PLACE_ONE, InventoryAction.SWAP_WITH_CURSOR,
            InventoryAction.MOVE_TO_OTHER_INVENTORY, InventoryAction.HOTBAR_SWAP,
            InventoryAction.DROP_ALL_SLOT, InventoryAction.DROP_ONE_SLOT,
            InventoryAction.DROP_ALL_CURSOR, InventoryAction.DROP_ONE_CURSOR);

    private final AvatarManager avatars;

    public AvatarMenuListener(AvatarManager avatars) {
        this.avatars = avatars;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof AvatarMenu menu)) return;
        AvatarSettings s = avatars.settings();
        InventoryAction action = event.getAction();
        if (menu.closed || !s.editable() || !ALLOWED.contains(action)
                || !(event.getWhoClicked() instanceof Player viewer)) {
            event.setCancelled(true);
            return;
        }
        int slot = event.getRawSlot();
        boolean top = slot >= 0 && slot < AvatarMenu.SIZE;

        if (!top) {
            // 아래 인벤토리에서 Shift 클릭: 직접 옮겨서 잠금 칸에 들어가지 않게 함
            if (action == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
                event.setCancelled(true);
                ItemStack current = event.getCurrentItem();
                if (event.getClickedInventory() == null || empty(current)) return;
                event.getClickedInventory().setItem(event.getSlot(), shiftIn(menu.inventory, current.clone()));
                avatars.scheduleSync(menu.owner, viewer);
            }
            return;
        }
        if (AvatarMenu.dataIndex(slot) < 0) {
            event.setCancelled(true);
            return;
        }
        ItemStack current = event.getCurrentItem();
        ItemStack incoming = switch (action) {
            case PLACE_ALL, PLACE_SOME, PLACE_ONE, SWAP_WITH_CURSOR -> event.getCursor();
            case HOTBAR_SWAP -> event.getClick() == ClickType.SWAP_OFFHAND
                    ? viewer.getInventory().getItemInOffHand()
                    : viewer.getInventory().getItem(event.getHotbarButton());
            default -> null;
        };
        boolean takes = switch (action) {
            case PICKUP_ALL, PICKUP_HALF, PICKUP_SOME, PICKUP_ONE, DROP_ALL_SLOT, DROP_ONE_SLOT,
                 MOVE_TO_OTHER_INVENTORY, SWAP_WITH_CURSOR, HOTBAR_SWAP -> !empty(current);
            default -> false;
        };
        if (takes && bound(current, slot, s)) {
            event.setCancelled(true);
            PlatformText.actionBar(viewer, Component.text("귀속 저주 아이템은 뺄 수 없습니다.", NamedTextColor.RED));
            return;
        }
        if (!empty(incoming)) {
            int result = switch (action) {
                case PLACE_ONE -> 1 + (empty(current) ? 0 : current.getAmount());
                case PLACE_ALL, PLACE_SOME -> incoming.getAmount() + (empty(current) ? 0 : current.getAmount());
                default -> incoming.getAmount();
            };
            if (unfits(slot, incoming, result, s)) {
                event.setCancelled(true);
                PlatformText.actionBar(viewer, Component.text("이 칸에는 넣을 수 없습니다.", NamedTextColor.RED));
                return;
            }
        }
        avatars.scheduleSync(menu.owner, viewer);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof AvatarMenu menu)) return;
        AvatarSettings s = avatars.settings();
        if (menu.closed || !s.editable()) {
            event.setCancelled(true);
            return;
        }
        for (var entry : event.getNewItems().entrySet()) {
            int slot = entry.getKey();
            if (slot >= AvatarMenu.SIZE) continue;
            if (AvatarMenu.dataIndex(slot) < 0
                    || unfits(slot, entry.getValue(), entry.getValue().getAmount(), s)) {
                event.setCancelled(true);
                return;
            }
        }
        if (event.getWhoClicked() instanceof Player viewer) avatars.scheduleSync(menu.owner, viewer);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof AvatarMenu menu) || menu.closed) return;
        if (event.getPlayer() instanceof Player viewer) avatars.closeViewer(menu.owner, menu, viewer);
    }

    private static boolean unfits(int slot, ItemStack item, int amount, AvatarSettings s) {
        if (!s.restrictArmorSlot() || !AvatarMenu.isArmorSlot(slot)) return false;
        return amount > 1 || equipmentSlot(item) != AvatarMenu.armorType(slot);
    }

    private static boolean bound(ItemStack item, int slot, AvatarSettings s) {
        return s.bindingLock() && item.containsEnchantment(Enchantment.BINDING_CURSE)
                && (s.bindingEverywhere() || AvatarMenu.isArmorSlot(slot));
    }

    private static EquipmentSlot equipmentSlot(ItemStack item) {
        return item.getType().getEquipmentSlot();
    }

    /** 방어구는 빈 방어구 칸, 나머지는 9~44 칸으로. 남은 아이템(없으면 null)을 반환 */
    private static ItemStack shiftIn(Inventory menu, ItemStack item) {
        for (int slot = 3; slot <= 6; slot++) {
            if (equipmentSlot(item) == AvatarMenu.armorType(slot) && empty(menu.getItem(slot))) {
                ItemStack one = item.clone();
                one.setAmount(1);
                menu.setItem(slot, one);
                item.setAmount(item.getAmount() - 1);
                return PlatformItems.isEmpty(item) ? null : item;
            }
        }
        for (int slot = 9; slot < AvatarMenu.SIZE && item.getAmount() > 0; slot++) {
            ItemStack there = menu.getItem(slot);
            if (empty(there) || !there.isSimilar(item)) continue;
            int move = Math.min(item.getAmount(), there.getMaxStackSize() - there.getAmount());
            if (move <= 0) continue;
            there.setAmount(there.getAmount() + move);
            menu.setItem(slot, there);
            item.setAmount(item.getAmount() - move);
        }
        for (int slot = 9; slot < AvatarMenu.SIZE && item.getAmount() > 0; slot++) {
            if (!empty(menu.getItem(slot))) continue;
            menu.setItem(slot, item.clone());
            return null;
        }
        return item.getAmount() > 0 ? item : null;
    }

    private static boolean empty(ItemStack item) {
        return PlatformItems.isEmpty(item);
    }
}
