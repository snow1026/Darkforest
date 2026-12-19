package io.github.lumpq.darkforest.text.adapter;

import io.github.lumpq.darkforest.adapter.VersionedAdapter;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public interface TextAdapter extends VersionedAdapter {
    Component displayName(ItemMeta meta);
    List<Component> lore(ItemMeta meta);
    void displayName(ItemMeta meta, Component component);
    void lore(ItemMeta meta, List<Component> components);
    void customName(Entity entity, Component component);
    void displayName(Player player, Component component);
    void playerListName(Player player, Component component);
    void playerListFooter(Player player, Component component);
    int ping(Player player);
    void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut);
    void actionBar(Player player, Component component);
    void kick(Player player, Component component);
    Inventory createInventory(InventoryHolder holder, int size, Component title);
    void send(CommandSender sender, Component component);
    void playSound(Player player, Key key, SoundCategory category, float volume, float pitch);
    void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, Component message);
    boolean teleportAsync(Player player, Location destination);
}
