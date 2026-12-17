package io.github.lumpq.darkforest.force.engine;

import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

/** lore.refresh-on-join: 접속할 때 인벤토리의 강화 아이템 lore 를 현재 설정으로 갱신 */
public final class JoinListener implements Listener {
    private final Plugin plugin;

    public JoinListener(Plugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!ForceApiEngine.isActive() || !Force.config().lore().refreshOnJoin()) return;
        Player p = e.getPlayer();
        PlatformScheduler.runEntityLater(plugin, p, () -> {
            if (p.isOnline()) Force.refreshInventory(p);
        }, 20L);
    }
}
