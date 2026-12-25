package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.end.EndState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 엔드 출입 제한 / 낙하 입장 / 엔드시티 제한 / 드래곤 부활 차단 */
public final class EndListener implements Listener {

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EndAccess access;
    private final Map<UUID, Long> falling = new ConcurrentHashMap<>();   // uuid -> 만료 시각
    private final Map<UUID, Long> lastMsg = new ConcurrentHashMap<>();

    public EndListener(DarkforestImpl darkforest, EndAccess access) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.access = access;
    }

    private static boolean isNotEnd(World w) {
        return w.getEnvironment() != World.Environment.THE_END;
    }

    private static boolean canBypassEndLimits(Player player) {
        return player.hasPermission("darkforest.end.bypass") || player.hasPermission("enderedit.bypass");
    }

    private boolean throttled(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastMsg.get(p.getUniqueId());
        if (last != null && now - last < 3000) return true;
        lastMsg.put(p.getUniqueId(), now);
        return false;
    }

    // ---------- 엔드 입장 제한 ----------
    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        if (e.getCause() != TeleportCause.END_PORTAL) return;
        Location to = e.getTo();
        if (isNotEnd(Objects.requireNonNull(Objects.requireNonNull(to).getWorld()))) return;
        Player p = e.getPlayer();
        if (canBypassEndLimits(p)) return;

        var state = access.state();
        if (state == EndState.OPEN) return;

        e.setCancelled(true);
        p.setVelocity(p.getLocation().getDirection().multiply(-0.6).setY(0.3)); // 포탈에서 살짝 밀어냄
        if (throttled(p)) return;
        if (state == EndState.DRAGON_CLOSED) {
            darkforest.send(p, "end-closed-dragon");
        } else {
            darkforest.send(p, "end-closed", Var.text("next", access.nextOpeningText()));
        }
    }

    // ---------- 엔드시티(관문) 차단 ----------
    @EventHandler(ignoreCancelled = true)
    public void onGateway(PlayerTeleportEvent e) {
        if (e.getCause() != TeleportCause.END_GATEWAY) return;
        if (plugin.getConfig().getBoolean("end-city.allow-access", true)) return;
        Player p = e.getPlayer();
        if (canBypassEndLimits(p)) return;
        e.setCancelled(true);
        if (!throttled(p)) darkforest.send(p, "end-city-denied");
    }

    // ---------- 엔드 입장 시 하늘에서 낙하 ----------
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        falling.remove(p.getUniqueId());
        if (isNotEnd(p.getWorld())) return;
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("end-fall.enabled", true)) return;

        Scheduler.runEntity(plugin, p, () -> {
            if (!p.isOnline() || isNotEnd(p.getWorld())) return;
            double max = p.getWorld().getMaxHeight() - 1;
            double y = Math.min(cfg.getDouble("end-fall.height", 200), max);
            Location loc = p.getLocation();
            if (y <= loc.getY()) return;
            loc.setY(y);
            Scheduler.teleport(plugin, p, loc);
            p.setFallDistance(0f);
            falling.put(p.getUniqueId(), System.currentTimeMillis() + 60_000L);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        Long expire = falling.remove(p.getUniqueId());
        if (expire != null && expire > System.currentTimeMillis()
                && plugin.getConfig().getBoolean("end-fall.cancel-fall-damage", true)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        falling.remove(e.getPlayer().getUniqueId());
        lastMsg.remove(e.getPlayer().getUniqueId());
    }

    // ---------- 드래곤 부활 차단 (수정 설치 취소) ----------
    @EventHandler(ignoreCancelled = true)
    public void onPlaceCrystal(EntityPlaceEvent e) {
        if (e.getEntityType() != EntityType.END_CRYSTAL) return;
        if (plugin.getConfig().getBoolean("dragon.respawn.allowed", true)) return;
        var block = e.getBlock();
        World w = block.getWorld();
        if (isNotEnd(w)) return;

        Location center = new Location(w, 0, 64, 0);
        var battle = w.getEnderDragonBattle();
        if (battle != null && battle.getEndPortalLocation() != null) center = battle.getEndPortalLocation();

        if (Math.abs(block.getX() - center.getBlockX()) <= 4 && Math.abs(block.getZ() - center.getBlockZ()) <= 4) {
            e.setCancelled(true);
            if (e.getPlayer() != null) darkforest.send(e.getPlayer(), "dragon-respawn-denied");
        }
    }

    // ---------- 1초마다: 폐쇄 시 퇴장 / 중앙섬 밖 제한 ----------
    public void tick() {
        var cfg = plugin.getConfig();
        boolean open = access.state() == EndState.OPEN;
        boolean kick = cfg.getBoolean("end-access.kick-players-on-close", true);
        boolean cityAllowed = cfg.getBoolean("end-city.allow-access", true);
        double radius = cfg.getDouble("end-city.main-island-radius", 700);
        Location fallbackSpawn = Bukkit.getWorlds().getFirst().getSpawnLocation();

        for (Player player : Bukkit.getOnlinePlayers()) {
            Scheduler.runEntity(plugin, player, () -> {
                World world = player.getWorld();
                if (isNotEnd(world) || canBypassEndLimits(player)) return;
                if (!open && kick) {
                    Location destination = player.getRespawnLocation();
                    if (destination == null) destination = fallbackSpawn;
                    Scheduler.teleport(plugin, player, destination);
                    darkforest.send(player, "kicked-out");
                    return;
                }
                if (!cityAllowed) {
                    Location location = player.getLocation();
                    if (Math.hypot(location.getX(), location.getZ()) > radius) {
                        Scheduler.teleport(plugin, player, world.getSpawnLocation());
                        darkforest.send(player, "outer-island-denied");
                    }
                }
            });
        }
    }
}
