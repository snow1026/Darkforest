package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.pylon.event.PylonPlaceEvent;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 파일런의 설치, 파괴, 보호, 메뉴 열기와 선물보관함 지급 */
public final class PylonListener implements Listener {
    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final PylonMenus menus;

    public PylonListener(DarkforestImpl darkforest, PylonMenus menus) {
        this.darkforest = darkforest;
        this.pylons = darkforest.pylonService();
        this.menus = menus;
    }

    // ------------------------------------------------------------ 제작과 설치
    /** 데이터팩을 다시 읽어 바닐라 조합법이 돌아와도 신호기 대신 파일런이 나오게 함 */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType() != Material.BEACON || !pylons.recipe().active() || pylons.decoys().is(result)) return;
        event.getInventory().setResult(pylons.recipe().craftable() ? pylons.item(result.getAmount()) : null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.BEACON) return;
        boolean decoy = pylons.decoys().is(event.getItemInHand());
        if (!pylons.enabled()) {
            if (!decoy && !PylonService.ITEM.equals(darkforest.items().idOf(event.getItemInHand()))) return;
            event.setCancelled(true);
            pylons.notice().send(event.getPlayer(), "not-running");
            return;
        }
        String refusal = decoy ? pylons.decoys().refusal(event.getPlayer(), event.getBlockPlaced()) : pylons.refusal(event.getPlayer(), event.getBlockPlaced());
        if (refusal == null) {
            if (decoy) return;
            PylonPlaceEvent place = new PylonPlaceEvent(event.getPlayer(), event.getBlockPlaced(), darkforest.familyService().familyOf(event.getPlayer().getUniqueId()).familyName());
            org.bukkit.Bukkit.getPluginManager().callEvent(place);
            if (!place.isCancelled()) return;
            event.setCancelled(true);
            if (place.getCancelMessage() != null) TextUtil.send(event.getPlayer(), place.getCancelMessage());
            return;
        }
        event.setCancelled(true);
        pylons.notice().send(event.getPlayer(), refusal, Var.text("height", pylons.height(event.getBlock().getWorld())), Var.text("level", pylons.heightName(event.getBlock().getWorld())), Var.text("rule", pylons.heightRule()),
                Var.text("limit", pylons.config().getInt(decoy ? "pylon.decoy.max-per-family" : "pylon.place.max-per-family", 0)));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlaced(BlockPlaceEvent event) {
        if (event.getBlockPlaced().getType() != Material.BEACON || !pylons.enabled()) return;
        if (pylons.decoys().is(event.getItemInHand())) pylons.decoys().placed(event.getPlayer(), event.getBlockPlaced());
        else pylons.placed(event.getPlayer(), event.getBlockPlaced());
    }

    // ------------------------------------------------------------ 파괴
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (pylons.inBarrier(event.getBlock())) {
            event.setCancelled(true);
            return;
        }
        PylonData pylon = pylons.at(event.getBlock());
        PylonData decoy = pylon == null ? pylons.decoys().at(event.getBlock()) : null;
        if (pylon == null && decoy == null) return;
        String refusal = decoy != null ? pylons.decoys().breakRefusal(event.getPlayer(), decoy) : pylons.breakRefusal(event.getPlayer(), pylon);
        if (refusal != null) {
            event.setCancelled(true);
            pylons.notice().send(event.getPlayer(), refusal);
            return;
        }
        event.setDropItems(false); // 파일런 아이템은 설정에 따라 따로 떨어뜨림
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBroken(BlockBreakEvent event) {
        PylonData pylon = pylons.at(event.getBlock());
        if (pylon != null) pylons.destroy(pylon, event.getPlayer());
        else if (event.getBlock().getType() == Material.BEACON && pylons.decoys().at(event.getBlock()) instanceof PylonData decoy) pylons.decoys().destroy(decoy, event.getPlayer());
    }

    /** 폭발, 위더, 엔더 드래곤으로는 부서지지 않음 */
    private void protect(List<Block> blocks) {
        if (!pylons.pylons().isEmpty() || !pylons.decoys().all().isEmpty()) blocks.removeIf(block -> guarded(block) || pylons.inBarrier(block));
    }

    private boolean guarded(Block block) { return block.getType() == Material.BEACON && (pylons.at(block) != null || pylons.decoys().at(block) != null); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) { protect(event.blockList()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) { protect(event.blockList()); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (guarded(event.getBlock())) event.setCancelled(true);
    }

    // ------------------------------------------------------------ 메뉴
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || block == null || block.getType() != Material.BEACON) return;
        PylonData real = pylons.at(block);
        PylonData pylon = real != null ? real : pylons.decoys().at(block);
        if (pylon == null || event.useInteractedBlock() == Event.Result.DENY) return;
        Player player = event.getPlayer();
        if (player.isSneaking() && event.getItem() != null) return; // 옆에 블록을 놓으려는 동작
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        if (family == null || !family.familyName().equalsIgnoreCase(pylon.family)) pylons.notice().send(player, "menu-enemy");
        else if (real == null) pylons.notice().send(player, "decoy-own");
        else if (!pylon.active) pylons.notice().send(player, "menu-inactive");
        else Scheduler.runEntity(darkforest.plugin(), player, () -> {
            if (menus.openMain(player, pylon)) pylons.sound(player, "open");
        });
    }

    // ------------------------------------------------------------ 창고
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PylonStorage.Page page) || !(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        PylonData pylon = pylons.byId(page.pylon);
        if (page.closed || pylon == null) {
            event.setCancelled(true);
            return;
        }
        if (slot >= page.nav && slot < event.getView().getTopInventory().getSize()) {
            event.setCancelled(true);
            int target = slot == page.nav + 3 ? page.index - 1 : slot == page.nav + 5 ? page.index + 1 : -1;
            if (target >= 0 && !ItemUtil.isEmpty(event.getCurrentItem()) && !event.getCurrentItem().isSimilar(page.inventory.getItem(page.nav))) pylons.sound(player, "click");
            if (target >= 0) Scheduler.runEntity(darkforest.plugin(), player, () -> pylons.storage().open(player, pylon, target));
            return;
        }
        boolean top = slot >= 0 && slot < page.nav;
        ItemStack swapped = event.getClick() == ClickType.NUMBER_KEY ? player.getInventory().getItem(event.getHotbarButton())
                : event.getClick() == ClickType.SWAP_OFFHAND ? player.getInventory().getItemInOffHand() : null;
        // 정찰용 겉날개처럼 잠긴 아이템과 설정에서 막은 아이템은 창고로 옮길 수 없음
        if (menus.scout().locked(event.getCurrentItem()) || menus.scout().locked(event.getCursor()) || menus.scout().locked(swapped)) event.setCancelled(true);
        else if (top ? pylons.storage().blocked(event.getCursor()) || pylons.storage().blocked(swapped) : event.isShiftClick() && pylons.storage().blocked(event.getCurrentItem())) {
            event.setCancelled(true);
            pylons.notice().send(player, "storage-blocked");
        }
        else pylons.storage().changed(page, player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PylonStorage.Page page) || !(event.getWhoClicked() instanceof Player player)) return;
        if (page.closed || event.getRawSlots().stream().anyMatch(slot -> slot >= page.nav && slot < event.getView().getTopInventory().getSize())
                || event.getRawSlots().stream().anyMatch(slot -> slot < page.nav) && (pylons.storage().blocked(event.getOldCursor()) || menus.scout().locked(event.getOldCursor()))) event.setCancelled(true);
        else pylons.storage().changed(page, player);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof PylonStorage.Page page && !page.closed) pylons.storage().save(page.pylon);
        if (event.getPlayer() instanceof Player player) pylons.gifts().sweep(player);
    }

    // ------------------------------------------------------------ 선물보관함
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack item = event.getItem().getItemStack();
        ItemStack rest = pylons.gifts().collect(player, item);
        if (rest == item) return;
        if (rest == null) {
            event.setCancelled(true);
            event.getItem().remove();
        } else {
            event.getItem().setItemStack(rest);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().discoverRecipe(pylons.recipe().key());
        event.getPlayer().discoverRecipe(pylons.decoyRecipe().key());
        pylons.joined(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { pylons.forget(event.getPlayer().getUniqueId()); }
}
