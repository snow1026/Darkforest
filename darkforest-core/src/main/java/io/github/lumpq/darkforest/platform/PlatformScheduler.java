package io.github.lumpq.darkforest.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class PlatformScheduler {
    private static final long START_NANOS = System.nanoTime();
    private static volatile Plugin plugin;
    private static final Set<String> ONLINE_NAMES = ConcurrentHashMap.newKeySet();

    @FunctionalInterface
    public interface TaskHandle {
        void cancel();
    }

    private PlatformScheduler() {}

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

    public static TaskHandle runGlobal(Plugin owner, Runnable action) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        Object task = invoke(scheduler, "run", owner, consumer(action));
        if (scheduler != null) return task == null ? () -> { } : handle(task);
        return handle(Bukkit.getScheduler().runTask(owner, action));
    }

    public static TaskHandle runGlobal(Runnable action) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("PlatformScheduler has not been initialized");
        return runGlobal(owner, action);
    }

    public static TaskHandle runGlobalLater(Plugin owner, Runnable action, long delay) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        Object task = invoke(scheduler, "runDelayed", owner, consumer(action), delay);
        if (scheduler != null) return task == null ? () -> { } : handle(task);
        return handle(Bukkit.getScheduler().runTaskLater(owner, action, delay));
    }

    public static TaskHandle runGlobalTimer(Plugin owner, Runnable action, long delay, long period) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        Object task = invoke(scheduler, "runAtFixedRate", owner, consumer(action), delay, period);
        if (scheduler != null) return task == null ? () -> { } : handle(task);
        return handle(Bukkit.getScheduler().runTaskTimer(owner, action, delay, period));
    }

    public static TaskHandle runEntity(Entity entity, Runnable action) {
        return runEntity(entity, action, () -> { }, 0L, 0L);
    }

    public static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired) {
        return runEntity(entity, action, retired, 0L, 0L);
    }

    public static TaskHandle runEntityLater(Entity entity, Runnable action, long delay) {
        return runEntity(entity, action, () -> { }, delay, 0L);
    }

    private static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired, long delay, long period) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("PlatformScheduler has not been initialized");
        Object entityScheduler = invoke(entity, "getScheduler");
        Object callback = consumer(action);
        Object task = period > 0
                ? invoke(entityScheduler, "runAtFixedRate", owner, callback, retired, delay, period)
                : delay > 0
                ? invoke(entityScheduler, "runDelayed", owner, callback, retired, delay)
                : invoke(entityScheduler, "run", owner, callback, retired);
        if (entityScheduler != null) return task == null ? () -> { } : handle(task);
        if (period > 0) return handle(Bukkit.getScheduler().runTaskTimer(owner, action, delay, period));
        return delay > 0
                ? handle(Bukkit.getScheduler().runTaskLater(owner, action, delay))
                : handle(Bukkit.getScheduler().runTask(owner, action));
    }

    public static TaskHandle runRegion(Plugin owner, Location location, Runnable action) {
        Object scheduler = scheduler("getRegionScheduler");
        Object task = invoke(scheduler, "runAt", owner, location, consumer(action));
        if (scheduler != null) return task == null ? () -> { } : handle(task);
        return handle(Bukkit.getScheduler().runTask(owner, action));
    }

    public static void runAsync(Plugin owner, Runnable action) {
        Object scheduler = scheduler("getAsyncScheduler");
        Object task = invoke(scheduler, "runNow", owner, consumer(action));
        if (scheduler == null) Bukkit.getScheduler().runTaskAsynchronously(owner, action);
    }

    public static void runFor(CommandSender sender, Runnable action) {
        if (sender instanceof Player player) runEntity(player, action);
        else runGlobal(plugin, action);
    }

    public record CommandSenderTarget(Entity entity) {}

    public static TaskHandle runEntityLater(Plugin owner, Entity entity, Runnable action, long delay) {
        Object entityScheduler = invoke(entity, "getScheduler");
        Object task = invoke(entityScheduler, "runDelayed", owner, consumer(action), empty(), delay);
        if (entityScheduler != null) return task == null ? () -> { } : handle(task);
        return handle(Bukkit.getScheduler().runTaskLater(owner, action, delay));
    }

    private static Object scheduler(String method) {
        try {
            return Bukkit.class.getMethod(method).invoke(null);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static Consumer<Object> consumer(Runnable action) {
        return ignored -> action.run();
    }

    private static Runnable empty() {
        return () -> { };
    }

    private static Object invoke(Object target, String methodName, Object... arguments) {
        if (target == null) return null;
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(methodName) || method.getParameterCount() != arguments.length) continue;
            try {
                Object result = method.invoke(target, arguments);
                return method.getReturnType() == void.class ? Boolean.TRUE : result;
            } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private static TaskHandle handle(Object task) {
        if (task instanceof BukkitTask bukkitTask) return bukkitTask::cancel;
        return () -> invoke(task, "cancel");
    }
}
