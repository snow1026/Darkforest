package io.github.lumpq.darkforest.core.util;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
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
import org.bukkit.plugin.Plugin;

import java.util.List;

public final class TextUtil {

    private TextUtil() {}

    public static Component displayName(ItemMeta meta) {
        return DarkforestImpl.get().bridge().text().displayName(meta);
    }

    public static List<Component> lore(ItemMeta meta) {
        return DarkforestImpl.get().bridge().text().lore(meta);
    }

    public static Component effectiveName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component displayName = meta == null ? null : displayName(meta);
        return displayName != null ? displayName : Component.translatable("item." + DarkforestImpl.get().bridge().registries().materialKey(item.getType()).toString().replace(':', '.'));
    }

    public static void playSound(Player player, Key key, float volume, float pitch) {
        DarkforestImpl.get().bridge().text().playSound(player, key, SoundCategory.MASTER, volume, pitch);
    }

    public static void broadcastSound(Plugin owner, Key key, float volume, float pitch) {
        Scheduler.runGlobal(owner, () -> Bukkit.getOnlinePlayers().forEach(player -> Scheduler.runEntity(owner, player, () -> playSound(player, key, volume, pitch))));
    }

    public static void send(CommandSender sender, Component component) {
        DarkforestImpl.get().bridge().text().send(sender, component);
    }

    public static void actionBar(Player player, Component component) {
        DarkforestImpl.get().bridge().text().actionBar(player, component);
    }

    public static void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        DarkforestImpl.get().bridge().text().showTitle(player, title, subtitle, fadeIn, stay, fadeOut);
    }

    public static void displayName(ItemMeta meta, Component component) {
        DarkforestImpl.get().bridge().text().displayName(meta, component);
    }

    public static void lore(ItemMeta meta, List<Component> components) {
        DarkforestImpl.get().bridge().text().lore(meta, components);
    }

    public static void customName(Entity entity, Component component) {
        DarkforestImpl.get().bridge().text().customName(entity, component);
    }

    public static void displayName(Player player, Component component) {
        DarkforestImpl.get().bridge().text().displayName(player, component);
    }

    public static void playerListName(Player player, Component component) {
        DarkforestImpl.get().bridge().text().playerListName(player, component);
    }

    public static void playerListFooter(Player player, Component component) {
        DarkforestImpl.get().bridge().text().playerListFooter(player, component);
    }

    public static int ping(Player player) {
        return DarkforestImpl.get().bridge().text().ping(player);
    }

    public static void kick(Player player, Component component) {
        DarkforestImpl.get().bridge().text().kick(player, component);
    }

    public static Inventory createInventory(InventoryHolder holder, int size, Component title) {
        return DarkforestImpl.get().bridge().text().createInventory(holder, size, title);
    }

    public static void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, Component message) {
        DarkforestImpl.get().bridge().text().disallow(event, result, message);
    }

    public static void broadcast(Plugin owner, Component component) {
        Scheduler.runGlobal(owner, () -> Bukkit.getOnlinePlayers().forEach(player -> Scheduler.runEntity(owner, player, () -> send(player, component))));
    }

    public static void teleport(Player player, Location destination) {
        if (!DarkforestImpl.get().bridge().text().teleportAsync(player, destination)) player.teleport(destination);
    }

    public static void teleport(Entity entity, Location destination) {
        entity.teleport(destination);
    }
}