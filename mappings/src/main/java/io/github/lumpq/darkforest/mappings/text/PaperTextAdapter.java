package io.github.lumpq.darkforest.mappings.text;

import io.github.lumpq.darkforest.text.adapter.TextAdapter;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

public abstract class PaperTextAdapter implements TextAdapter {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private final String minecraftVersion;

    protected PaperTextAdapter(String minecraftVersion) {
        this.minecraftVersion = java.util.Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public Component displayName(ItemMeta meta) {
        Object value = invokeResult(meta, "displayName");
        if (value instanceof Component component) return component;
        String legacy = meta.getDisplayName();
        return legacy.isEmpty() ? null : LEGACY.deserialize(legacy);
    }

    @Override
    public List<Component> lore(ItemMeta meta) {
        Object value = invokeResult(meta, "lore");
        if (value instanceof List<?> components && components.stream().allMatch(Component.class::isInstance)) {
            @SuppressWarnings("unchecked")
            List<Component> result = (List<Component>) components;
            return result;
        }
        List<String> legacy = meta.getLore();
        if (legacy == null) return List.of();
        List<Component> result = new ArrayList<>(legacy.size());
        for (String line : legacy) result.add(LEGACY.deserialize(line));
        return result;
    }

    @Override
    public void displayName(ItemMeta meta, Component component) {
        if (!invoke(meta, "displayName", new Class<?>[]{Component.class}, component)) {
            meta.setDisplayName(LEGACY.serialize(component));
        }
    }

    @Override
    public void lore(ItemMeta meta, List<Component> components) {
        if (!invoke(meta, "lore", new Class<?>[]{List.class}, components)) {
            meta.setLore(components == null ? null : components.stream().map(LEGACY::serialize).toList());
        }
    }

    @Override
    public void customName(Entity entity, Component component) {
        if (!invoke(entity, "customName", new Class<?>[]{Component.class}, component)) {
            entity.setCustomName(LEGACY.serialize(component));
        }
    }

    @Override
    public void displayName(Player player, Component component) {
        String legacy = LEGACY.serialize(component);
        if (!invoke(player, "displayName", new Class<?>[]{Component.class}, component)) player.setDisplayName(legacy);
        player.setCustomName(legacy);
        player.setCustomNameVisible(true);
    }

    @Override
    public void playerListName(Player player, Component component) {
        if (!invoke(player, "playerListName", new Class<?>[]{Component.class}, component)) {
            player.setPlayerListName(LEGACY.serialize(component));
        }
    }

    @Override
    public void playerListFooter(Player player, Component component) {
        invoke(player, "sendPlayerListFooter", new Class<?>[]{Component.class}, component);
    }

    @Override
    public int ping(Player player) {
        Object value = invokeResult(player, "getPing");
        return value instanceof Number number ? number.intValue() : 0;
    }

    @Override
    public void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        net.kyori.adventure.title.Title adventureTitle = net.kyori.adventure.title.Title.title(title, subtitle,
                net.kyori.adventure.title.Title.Times.times(
                        java.time.Duration.ofMillis(fadeIn * 50L), java.time.Duration.ofMillis(stay * 50L),
                        java.time.Duration.ofMillis(fadeOut * 50L)));
        if (!invoke(player, "showTitle", new Class<?>[]{net.kyori.adventure.title.Title.class}, adventureTitle)) {
            invoke(player, "sendTitle", new Class<?>[]{String.class, String.class},
                    LEGACY.serialize(title), LEGACY.serialize(subtitle));
        }
    }

    @Override
    public void actionBar(Player player, Component component) {
        player.sendActionBar(component);
    }

    @Override
    public void kick(Player player, Component component) {
        if (!invoke(player, "kick", new Class<?>[]{Component.class}, component)) {
            player.kickPlayer(LEGACY.serialize(component));
        }
    }

    @Override
    public Inventory createInventory(InventoryHolder holder, int size, Component title) {
        try {
            Method method = Bukkit.class.getMethod("createInventory", InventoryHolder.class, int.class,
                    Component.class);
            return (Inventory) method.invoke(null, holder, size, title);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return Bukkit.createInventory(holder, size, LEGACY.serialize(title));
        }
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
        event.disallow(result, LEGACY.serialize(message));
    }

    @Override
    public boolean teleportAsync(Player player, Location destination) {
        try {
            player.getClass().getMethod("teleportAsync", Location.class).invoke(player, destination);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static boolean invoke(Object target, String name, Class<?>[] parameterTypes, Object... arguments) {
        try {
            target.getClass().getMethod(name, parameterTypes).invoke(target, arguments);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private static Object invokeResult(Object target, String name) {
        try {
            return target.getClass().getMethod(name).invoke(target);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }
}