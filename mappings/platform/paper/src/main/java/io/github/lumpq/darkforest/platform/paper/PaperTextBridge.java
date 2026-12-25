package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.text.TextBridge;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Duration;
import java.util.List;

public final class PaperTextBridge implements TextBridge {

    @Override
    public Component displayName(ItemMeta meta) {
        return meta.displayName();
    }

    @Override
    public List<Component> lore(ItemMeta meta) {
        List<Component> lore = meta.lore();
        return lore == null ? List.of() : lore;
    }

    @Override
    public void displayName(ItemMeta meta, Component component) {
        meta.displayName(component);
    }

    @Override
    public void lore(ItemMeta meta, List<Component> components) {
        meta.lore(components);
    }

    @Override
    public void customName(Entity entity, Component component) {
        entity.customName(component);
    }

    @Override
    public void displayName(Player player, Component component) {
        player.displayName(component);
        player.customName(component);
        player.setCustomNameVisible(true);
    }

    @Override
    public void playerListName(Player player, Component component) {
        player.playerListName(component);
    }

    @Override
    public void playerListFooter(Player player, Component component) {
        player.sendPlayerListFooter(component);
    }

    @Override
    public int ping(Player player) {
        return player.getPing();
    }

    @Override
    public void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        Title adventureTitle = Title.title(title, subtitle,
                Title.Times.times(
                        Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L),
                        Duration.ofMillis(fadeOut * 50L)));
        player.showTitle(adventureTitle);
    }

    @Override
    public void actionBar(Player player, Component component) {
        player.sendActionBar(component);
    }

    @Override
    public void kick(Player player, Component component) {
        player.kick(component);
    }

    @Override
    public Inventory createInventory(InventoryHolder holder, int size, Component title) {
        return Bukkit.createInventory(holder, size, title);
    }

    @Override
    public void send(CommandSender sender, Component component) {
        sender.sendMessage(component);
    }

    @Override
    public void playSound(Player player, Key key, SoundCategory category, float volume, float pitch) {
        player.playSound(player.getLocation(), key.asString(), category, volume, pitch);
    }

    @Override
    public void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, Component message) {
        event.disallow(result, message);
    }

    @Override
    public boolean teleportAsync(Player player, Location destination) {
        player.teleportAsync(destination);
        return true;
    }

}
