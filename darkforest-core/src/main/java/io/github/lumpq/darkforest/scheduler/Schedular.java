package io.github.lumpq.darkforest.scheduler;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Schedular {
    private static final long START_NANOS = System.nanoTime();
    private static volatile Plugin plugin;
    private static final Set<String> ONLINE_NAMES = ConcurrentHashMap.newKeySet();

    @FunctionalInterface
    public interface TaskHandle {
        void cancel();
    }

    private Schedular() {}

    public static void initialize(Plugin owner) {
        plugin = owner;
    }

    public static int currentTick() {
        return (int) ((System.nanoTime() - START_NANOS) / 50_000_000L);
    }

    public static List<String> onlinePlayerNames() {
        return new ArrayList<>(ONLINE_NAMES);
    }

    public static void refreshOnlineNames() {
        Set<String> names = ConcurrentHashMap.newKeySet();
        Bukkit.getOnlinePlayers().forEach(player -> names.add(player.getName()));
        ONLINE_NAMES.clear();
        ONLINE_NAMES.addAll(names);
    }

    public static void runGlobal(Plugin owner, Runnable action) {
        Bukkit.getScheduler().runTask(owner, action);
    }

    public static void runGlobal(Runnable action) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("Scheduler has not been initialized");
        runGlobal(owner, action);
    }

    public static TaskHandle runGlobalTimer(Plugin owner, Runnable action, long delay, long period) {
        return handle(Bukkit.getScheduler().runTaskTimer(owner, action, delay, period));
    }

    public static TaskHandle runEntity(Entity entity, Runnable action) {
        return runEntity(entity, action, () -> { }, 0L);
    }

    public static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired) {
        return runEntity(entity, action, retired, 0L);
    }

    private static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired, long delay) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("Scheduler has not been initialized");
        if (!entity.isValid()) {
            retired.run();
            return () -> { };
        }
        Runnable guarded = () -> {
            if (entity.isValid()) action.run();
            else retired.run();
        };
        return delay > 0 ? handle(Bukkit.getScheduler().runTaskLater(owner, guarded, delay)) : handle(Bukkit.getScheduler().runTask(owner, guarded));
    }

    public static void runAsync(Plugin owner, Runnable action) {
        Bukkit.getScheduler().runTaskAsynchronously(owner, action);
    }

    public static void runFor(CommandSender sender, Runnable action) {
        if (sender instanceof Player player) runEntity(player, action);
        else runGlobal(plugin, action);
    }

    public static void runEntityLater(Plugin owner, Entity entity, Runnable action, long delay) {
        Bukkit.getScheduler().runTaskLater(owner, () -> {
            if (entity.isValid()) action.run();
        }, delay);
    }

    private static TaskHandle handle(BukkitTask task) {
        return task::cancel;
    }
}