package io.github.lumpq.darkforest.core.game.world;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class WorldSettingsListener implements Listener {
    private final JavaPlugin plugin;

    public WorldSettingsListener(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
    }

    public void applyToLoadedWorlds() {
        WorldSettings settings = settings();
        for (World world : Bukkit.getWorlds()) settings.applyBorder(world);
        for (Player player : Bukkit.getOnlinePlayers()) updateCompass(player, settings);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        settings().applyBorder(event.getWorld());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        updateCompass(event.getPlayer(), settings());
    }

    @EventHandler
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        updateCompass(event.getPlayer(), settings());
    }

    private void updateCompass(Player player, WorldSettings settings) {
        if (!settings.compassEnabled()) return;
        Location target = new Location(player.getWorld(), settings.compassTargetX(), settings.compassTargetY(), settings.compassTargetZ());
        player.setCompassTarget(target);
    }

    private WorldSettings settings() {
        return WorldSettings.from(plugin.getConfig());
    }
}