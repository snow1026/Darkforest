package io.github.lumpq.darkforest.core.pack;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 접속 시 리소스팩 전송(send.enabled)과 적용 여부 추적 */
public final class PackListener implements Listener {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;

    public PackListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!darkforest.pack().enabled() || !darkforest.pack().config().send.enabled()) return;
        Player p = e.getPlayer();
        Scheduler.runEntityLater(plugin, p, () -> {
            if (p.isOnline()) darkforest.pack().send(p);
        }, darkforest.pack().config().send.delayTicks());
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent e) {
        if (!darkforest.pack().enabled() || !e.getID().equals(darkforest.pack().packId())) return;
        switch (e.getStatus()) {
            case SUCCESSFULLY_LOADED -> darkforest.pack().markLoaded(e.getPlayer().getUniqueId(), true);
            case ACCEPTED, DOWNLOADED -> { }
            default -> darkforest.pack().markLoaded(e.getPlayer().getUniqueId(), false);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { darkforest.pack().markLoaded(e.getPlayer().getUniqueId(), false); }
}
