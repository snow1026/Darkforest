package io.github.lumpq.darkforest.platform;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Adventure presentation with Bukkit-compatible fallbacks for Spigot. */
public final class PlatformText {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final GsonComponentSerializer JSON = GsonComponentSerializer.gson();

    private PlatformText() {}

    public static String legacy(Component component) {
        return LEGACY.serialize(component);
    }

    public static Component displayName(ItemMeta meta) {
        Object value = invokeResult(meta, "displayName");
        if (value instanceof Component component) return component;
        String legacy = meta.getDisplayName();
        return legacy.isEmpty() ? null : LEGACY.deserialize(legacy);
    }

    public static List<Component> lore(ItemMeta meta) {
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

    public static Component effectiveName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component displayName = meta == null ? null : displayName(meta);
        return displayName != null ? displayName : Component.translatable("item."
                + PlatformAdapters.current().materialKey(item.getType()).toString().replace(':', '.'));
    }

    public static void playSound(Player player, Key key, float volume, float pitch) {
        player.playSound(player.getLocation(), key.asString(), SoundCategory.MASTER, volume, pitch);
    }

    public static void broadcastSound(Key key, float volume, float pitch) {
        PlatformScheduler.runGlobal(() -> Bukkit.getOnlinePlayers().forEach(player ->
                PlatformScheduler.runEntity(player, () -> playSound(player, key, volume, pitch))));
    }

    public static void send(CommandSender sender, Component component) {
        if (invoke(sender, "sendMessage", new Class<?>[]{Component.class}, component)) return;
        sender.spigot().sendMessage(net.md_5.bungee.chat.ComponentSerializer.parse(JSON.serialize(component)));
    }

    public static void actionBar(Player player, Component component) {
        if (invoke(player, "sendActionBar", new Class<?>[]{Component.class}, component)) return;
        player.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                net.md_5.bungee.chat.ComponentSerializer.parse(JSON.serialize(component)));
    }

    public static void showTitle(Player player, Component title, Component subtitle,
                                 int fadeIn, int stay, int fadeOut) {
        Object adventureTitle = net.kyori.adventure.title.Title.title(title, subtitle,
                net.kyori.adventure.title.Title.Times.times(
                        java.time.Duration.ofMillis(fadeIn * 50L),
                        java.time.Duration.ofMillis(stay * 50L),
                        java.time.Duration.ofMillis(fadeOut * 50L)));
        if (invoke(player, "showTitle", new Class<?>[]{net.kyori.adventure.title.Title.class}, adventureTitle)) return;
        invoke(player, "sendTitle", new Class<?>[]{String.class, String.class}, legacy(title), legacy(subtitle));
    }

    public static void displayName(ItemMeta meta, Component component) {
        if (!invoke(meta, "displayName", new Class<?>[]{Component.class}, component)) {
            meta.setDisplayName(legacy(component));
        }
    }

    public static void lore(ItemMeta meta, List<Component> components) {
        if (!invoke(meta, "lore", new Class<?>[]{List.class}, components)) {
            meta.setLore(components == null ? null : components.stream().map(PlatformText::legacy).toList());
        }
    }

    public static void customName(Entity entity, Component component) {
        if (!invoke(entity, "customName", new Class<?>[]{Component.class}, component)) {
            entity.setCustomName(legacy(component));
        }
    }

    public static void displayName(Player player, Component component) {
        String name = legacy(component);
        if (!invoke(player, "displayName", new Class<?>[]{Component.class}, component)) player.setDisplayName(name);
        player.setCustomName(name);
        player.setCustomNameVisible(true);
    }

    public static void playerListName(Player player, Component component) {
        if (!invoke(player, "playerListName", new Class<?>[]{Component.class}, component)) {
            player.setPlayerListName(legacy(component));
        }
    }

    public static void playerListFooter(Player player, Component component) {
        invoke(player, "sendPlayerListFooter", new Class<?>[]{Component.class}, component);
    }

    public static int ping(Player player) {
        try {
            return ((Number) player.getClass().getMethod("getPing").invoke(player)).intValue();
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return 0;
        }
    }

    public static void kick(Player player, Component component) {
        if (!invoke(player, "kick", new Class<?>[]{Component.class}, component)) {
            player.kickPlayer(legacy(component));
        }
    }

    public static Inventory createInventory(InventoryHolder holder, int size, Component title) {
        try {
            Method method = resolveMethod(Bukkit.class, "createInventory", InventoryHolder.class, int.class,
                    Component.class);
            return (Inventory) method.invoke(null, holder, size, title);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return Bukkit.createInventory(holder, size, legacy(title));
        }
    }

    private static Method resolveMethod(Class<?> type, String name, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        return type.getMethod(name, parameterTypes);
    }

    public static void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result,
                                Component message) {
        event.disallow(result, legacy(message));
    }

    public static void broadcast(Component component) {
        PlatformScheduler.runGlobal(() -> Bukkit.getOnlinePlayers().forEach(player ->
                PlatformScheduler.runEntity(player, () -> send(player, component))));
    }

    public static void teleport(Player player, Location destination) {
        try {
            player.getClass().getMethod("teleportAsync", Location.class).invoke(player, destination);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            player.teleport(destination);
        }
    }

    public static void teleport(Entity entity, Location destination) {
        entity.teleport(destination);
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
