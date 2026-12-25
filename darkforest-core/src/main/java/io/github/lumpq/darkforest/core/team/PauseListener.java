package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 게임을 멈춘 동안 피해, 건축, 상호작용, 이동을 막습니다. 무엇을 막을지는 team.yml 의 game.pause.block */
public final class PauseListener implements Listener {
    private final DarkforestImpl darkforest;
    private final GameService game;
    private final Map<UUID, Long> told = new ConcurrentHashMap<>();

    public PauseListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.game = darkforest.gameService();
    }

    private boolean blocks(String what) { return game.paused() && game.config().getBoolean("game.pause.block." + what, !what.equals("move")); }

    /** 크리에이티브 모드의 관리자는 문제를 고칠 수 있게 막지 않음 */
    private static boolean free(Player player) { return player.getGameMode() == GameMode.SPECTATOR || player.getGameMode() == GameMode.CREATIVE && player.hasPermission(Access.GAME); }

    private void deny(Player player, Cancellable event, String what) {
        if (!blocks(what) || free(player)) return;
        event.setCancelled(true);
        tell(player);
    }

    private void tell(Player player) {
        long now = System.currentTimeMillis();
        if (told.getOrDefault(player.getUniqueId(), 0L) > now) return;
        told.put(player.getUniqueId(), now + 3000);
        game.notice().send(player, "paused-action", game.pauseVars());
    }

    // ------------------------------------------------------------ 피해
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL || !blocks("damage")) return;
        Entity entity = event.getEntity();
        if (entity instanceof Player || darkforest.avatarManager() != null && darkforest.avatarManager().ownerOf(entity) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (blocks("damage") && event.getEntity() instanceof Player player && event.getFoodLevel() < player.getFoodLevel()) event.setCancelled(true);
    }

    // ------------------------------------------------------------ 건축
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) { deny(event.getPlayer(), event, "build"); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) { deny(event.getPlayer(), event, "build"); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) { if (blocks("build")) event.blockList().clear(); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent event) { if (blocks("build")) event.blockList().clear(); }

    // ------------------------------------------------------------ 상호작용
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.PHYSICAL || !blocks("interact") || free(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        if (event.getAction() == Action.PHYSICAL) event.setCancelled(true);
        else if (event.getClickedBlock() != null && event.getClickedBlock().getType().isInteractable()) tell(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent event) { deny(event.getPlayer(), event, "interact"); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onEntityAt(PlayerInteractAtEntityEvent event) { deny(event.getPlayer(), event, "interact"); }

    // ------------------------------------------------------------ 이동
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        Location from = event.getFrom();
        if (to == null || from.getX() == to.getX() && from.getZ() == to.getZ() || !blocks("move") || free(event.getPlayer())) return;
        Location back = from.clone();
        back.setY(Math.min(from.getY(), to.getY())); // 공중에 있던 사람은 떨어지게 둠
        back.setYaw(to.getYaw());
        back.setPitch(to.getPitch());
        event.setTo(back);
        tell(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (game.paused()) Scheduler.runEntityLater(darkforest.plugin(), event.getPlayer(), () -> game.notice().send(event.getPlayer(), "paused", game.pauseVars()), 40L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { told.remove(event.getPlayer().getUniqueId()); }
}
