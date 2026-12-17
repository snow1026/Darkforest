package io.github.lumpq.darkforest.pack;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;
import io.github.lumpq.darkforest.platform.PlatformScheduler;

/** 접속 시 리소스팩 전송(send.enabled)과 적용 여부 추적 */
public final class PackListener implements Listener {
    private final Plugin plugin;

    public PackListener(Plugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!Pack.enabled() || !Pack.config().send.enabled()) return;
        Player p = e.getPlayer();
        PlatformScheduler.runEntityLater(plugin, p, () -> {
            if (p.isOnline()) Pack.send(p);
        }, Pack.config().send.delayTicks());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        if (!Pack.enabled() || !e.getID().equals(Pack.packId())) return;
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> Pack.markLoaded(e.getPlayer().getUniqueId(), true);
            case ACCEPTED, DOWNLOADED -> { }
            default -> Pack.markLoaded(e.getPlayer().getUniqueId(), false);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { Pack.markLoaded(e.getPlayer().getUniqueId(), false); }
}
