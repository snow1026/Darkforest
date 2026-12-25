package io.github.lumpq.darkforest.platform.spigot;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Spigot에는 가상 표지판이 없어, 플레이어 머리 위의 빈칸에 표지판을 잠깐 놓고 입력이 끝나면 되돌립니다. */
final class SpigotSignInput implements Listener {
    private static final long TIMEOUT = 20L * 60 * 5;

    private record Pending(BlockState before, Consumer<List<String>> done) {}

    private final JavaPlugin plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();

    SpigotSignInput(JavaPlugin plugin) { this.plugin = plugin; }

    /** @return 표지판을 놓을 빈칸이 없으면 false */
    boolean open(Player player, List<String> lines, Consumer<List<String>> done) {
        restore(player.getUniqueId());
        Block block = spot(player.getLocation());
        if (block == null) return false;
        Pending entry = new Pending(block.getState(), done);
        pending.put(player.getUniqueId(), entry);
        block.setType(Material.OAK_SIGN, false);
        Sign sign = (Sign) block.getState();
        for (int i = 0; i < 4; i++) sign.getSide(Side.FRONT).setLine(i, i < lines.size() ? lines.get(i) : "");
        sign.update(true, false);
        // 클라이언트가 표지판을 받은 뒤에 창을 엶
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (pending.get(player.getUniqueId()) == entry && player.isOnline() && block.getState() instanceof Sign placed) player.openSign(placed, Side.FRONT);
        }, 2L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> { if (pending.get(player.getUniqueId()) == entry) restore(player.getUniqueId()); }, TIMEOUT);
        return true;
    }

    private static Block spot(Location at) {
        for (int up = 4; up >= 2; up--) {
            Block block = at.getBlock().getRelative(0, up, 0);
            if (block.getY() < at.getWorld().getMaxHeight() && block.getType().isAir()) return block;
        }
        return null;
    }

    private Pending restore(UUID id) {
        Pending entry = pending.remove(id);
        if (entry != null) entry.before.update(true, false);
        return entry;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEdit(SignChangeEvent event) {
        Pending entry = pending.get(event.getPlayer().getUniqueId());
        if (entry == null || !entry.before.getLocation().equals(event.getBlock().getLocation())) return;
        event.setCancelled(true);
        List<String> lines = List.of(line(event, 0), line(event, 1), line(event, 2), line(event, 3));
        Bukkit.getScheduler().runTask(plugin, () -> {
            restore(event.getPlayer().getUniqueId());
            entry.done.accept(lines);
        });
    }

    private static String line(SignChangeEvent event, int index) { return event.getLine(index) == null ? "" : event.getLine(index); }

    /** 입력하는 동안 표지판을 부수지 못하게 함 */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent event) {
        if (pending.values().stream().anyMatch(entry -> entry.before.getLocation().equals(event.getBlock().getLocation()))) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { restore(event.getPlayer().getUniqueId()); }

    @EventHandler
    public void onDisable(PluginDisableEvent event) { if (event.getPlugin() == plugin) for (UUID id : List.copyOf(pending.keySet())) restore(id); }
}
