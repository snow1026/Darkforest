package io.github.lumpq.darkforest.core.enhance.engine;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

/** lore.refresh-on-join: 접속할 때 인벤토리의 강화 아이템 lore 를 현재 설정으로 갱신 */
public final class JoinListener implements Listener {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;

    public JoinListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!darkforest.enhance().isActive() || !darkforest.enhanceEngine().config().lore().refreshOnJoin()) return;
        Player p = e.getPlayer();
        Scheduler.runEntityLater(plugin, p, () -> {
            if (p.isOnline()) darkforest.enhanceEngine().refreshInventory(p);
        }, 20L);
    }
}
