package io.github.lumpq.darkforest.util;

import io.github.lumpq.darkforest.adapter.PaperAdapters;
import io.github.lumpq.darkforest.scheduler.Schedular;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public final class TextUtil {

    private TextUtil() {}

    public static Component displayName(ItemMeta meta) {
        return PaperAdapters.current().text().displayName(meta);
    }

    public static List<Component> lore(ItemMeta meta) {
        return PaperAdapters.current().text().lore(meta);
    }

    public static Component effectiveName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component displayName = meta == null ? null : displayName(meta);
        return displayName != null ? displayName : Component.translatable("item." + PaperAdapters.current().registry().materialKey(item.getType()).toString().replace(':', '.'));
    }

    public static void playSound(Player player, Key key, float volume, float pitch) {
        PaperAdapters.current().text().playSound(player, key, SoundCategory.MASTER, volume, pitch);
    }

    public static void broadcastSound(Key key, float volume, float pitch) {
        Schedular.runGlobal(() -> Bukkit.getOnlinePlayers().forEach(player -> Schedular.runEntity(player, () -> playSound(player, key, volume, pitch))));
    }

    public static void send(CommandSender sender, Component component) {
        PaperAdapters.current().text().send(sender, component);
    }

    public static void actionBar(Player player, Component component) {
        PaperAdapters.current().text().actionBar(player, component);
    }

    public static void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        PaperAdapters.current().text().showTitle(player, title, subtitle, fadeIn, stay, fadeOut);
    }

    public static void displayName(ItemMeta meta, Component component) {
        PaperAdapters.current().text().displayName(meta, component);
    }

    public static void lore(ItemMeta meta, List<Component> components) {
        PaperAdapters.current().text().lore(meta, components);
    }

    public static void customName(Entity entity, Component component) {
        PaperAdapters.current().text().customName(entity, component);
    }

    public static void displayName(Player player, Component component) {
        PaperAdapters.current().text().displayName(player, component);
    }

    public static void playerListName(Player player, Component component) {
        PaperAdapters.current().text().playerListName(player, component);
    }

    public static void playerListFooter(Player player, Component component) {
        PaperAdapters.current().text().playerListFooter(player, component);
    }

    public static int ping(Player player) {
        return PaperAdapters.current().text().ping(player);
    }

    public static void kick(Player player, Component component) {
        PaperAdapters.current().text().kick(player, component);
    }

    public static Inventory createInventory(InventoryHolder holder, int size, Component title) {
        return PaperAdapters.current().text().createInventory(holder, size, title);
    }

    public static void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, Component message) {
        PaperAdapters.current().text().disallow(event, result, message);
    }

    public static void broadcast(Component component) {
        Schedular.runGlobal(() -> Bukkit.getOnlinePlayers().forEach(player -> Schedular.runEntity(player, () -> send(player, component))));
    }

    public static void teleport(Player player, Location destination) {
        if (!PaperAdapters.current().text().teleportAsync(player, destination)) player.teleport(destination);
    }

    public static void teleport(Entity entity, Location destination) {
        entity.teleport(destination);
    }
}