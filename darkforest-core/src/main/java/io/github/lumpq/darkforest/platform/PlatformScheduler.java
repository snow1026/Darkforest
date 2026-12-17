package io.github.lumpq.darkforest.platform;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.InvocationTargetException;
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

    public static void runGlobal(Plugin owner, Runnable action) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        if (scheduler != null) {
            Invocation scheduled = invoke(scheduler, "run", owner, consumer(action));
            if (scheduled.invoked()) return;
            throw new IllegalStateException("Global region scheduler does not expose run(Plugin, Consumer)");
        }
        Bukkit.getScheduler().runTask(owner, action);
    }

    public static void runGlobal(Runnable action) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("PlatformScheduler has not been initialized");
        runGlobal(owner, action);
    }

    public static TaskHandle runGlobalLater(Plugin owner, Runnable action, long delay) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        if (scheduler != null) {
            Invocation scheduled = invoke(scheduler, "runDelayed", owner, consumer(action), delay);
            if (scheduled.invoked()) return handle(scheduled.result());
            throw new IllegalStateException("Global region scheduler does not expose runDelayed");
        }
        return handle(Bukkit.getScheduler().runTaskLater(owner, action, delay));
    }

    public static TaskHandle runGlobalTimer(Plugin owner, Runnable action, long delay, long period) {
        Object scheduler = scheduler("getGlobalRegionScheduler");
        if (scheduler != null) {
            Invocation scheduled = invoke(scheduler, "runAtFixedRate", owner, consumer(action), delay, period);
            if (scheduled.invoked()) return handle(scheduled.result());
            throw new IllegalStateException("Global region scheduler does not expose runAtFixedRate");
        }
        return handle(Bukkit.getScheduler().runTaskTimer(owner, action, delay, period));
    }

    public static TaskHandle runEntity(Entity entity, Runnable action) {
        return runEntity(entity, action, () -> { }, 0L);
    }

    public static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired) {
        return runEntity(entity, action, retired, 0L);
    }

    public static TaskHandle runEntityLater(Entity entity, Runnable action, long delay) {
        return runEntity(entity, action, () -> { }, delay);
    }

    private static TaskHandle runEntity(Entity entity, Runnable action, Runnable retired, long delay) {
        Plugin owner = plugin;
        if (owner == null) throw new IllegalStateException("PlatformScheduler has not been initialized");
        Invocation schedulerResult = invoke(entity, "getScheduler");
        Object entityScheduler = schedulerResult.result();
        if (entityScheduler != null) {
            Invocation scheduled = delay > 0
                    ? invoke(entityScheduler, "runDelayed", owner, consumer(action), retired, delay)
                    : invoke(entityScheduler, "run", owner, consumer(action), retired);
            if (!scheduled.invoked()) {
                throw new IllegalStateException("Entity scheduler does not expose the requested scheduling method");
            }
            if (scheduled.result() == null) retired.run();
            return handle(scheduled.result());
        }
        return delay > 0
                ? handle(Bukkit.getScheduler().runTaskLater(owner, action, delay))
                : handle(Bukkit.getScheduler().runTask(owner, action));
    }

    public static void runRegion(Plugin owner, Location location, Runnable action) {
        Object scheduler = scheduler("getRegionScheduler");
        if (scheduler != null) {
            Invocation scheduled = invoke(scheduler, "execute", owner, location.getWorld(),
                    location.getBlockX() >> 4, location.getBlockZ() >> 4, action);
            if (scheduled.invoked()) return;
            throw new IllegalStateException("Region scheduler does not expose execute(Plugin, World, int, int, Runnable)");
        }
        Bukkit.getScheduler().runTask(owner, action);
    }

    public static void runAsync(Plugin owner, Runnable action) {
        Object scheduler = scheduler("getAsyncScheduler");
        if (scheduler != null) {
            Invocation scheduled = invoke(scheduler, "runNow", owner, consumer(action));
            if (scheduled.invoked()) return;
            throw new IllegalStateException("Async scheduler does not expose runNow(Plugin, Consumer)");
        }
        Bukkit.getScheduler().runTaskAsynchronously(owner, action);
    }

    public static void runFor(CommandSender sender, Runnable action) {
        if (sender instanceof Player player) runEntity(player, action);
        else runGlobal(plugin, action);
    }

    public record CommandSenderTarget(Entity entity) {}

    public static void runEntityLater(Plugin owner, Entity entity, Runnable action, long delay) {
        Object entityScheduler = invoke(entity, "getScheduler").result();
        if (entityScheduler != null) {
            Invocation scheduled = invoke(entityScheduler, "runDelayed", owner, consumer(action), empty(), delay);
            if (scheduled.invoked()) return;
            throw new IllegalStateException("Entity scheduler does not expose runDelayed");
        }
        Bukkit.getScheduler().runTaskLater(owner, action, delay);
    }

    private static Object scheduler(String method) {
        return invoke(Bukkit.getServer(), method).result();
    }

    private static Consumer<Object> consumer(Runnable action) {
        return ignored -> action.run();
    }

    private static Runnable empty() {
        return () -> { };
    }

    private static Invocation invoke(Object target, String methodName, Object... arguments) {
        if (target == null) return new Invocation(false, null);
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(methodName) || !accepts(method, arguments)) continue;
            try {
                Object result = method.invoke(target, arguments);
                return new Invocation(true, result);
            } catch (InvocationTargetException exception) {
                Throwable cause = exception.getCause();
                if (cause instanceof RuntimeException runtimeException) throw runtimeException;
                if (cause instanceof Error error) throw error;
                throw new IllegalStateException("Scheduler method failed: " + methodName, cause);
            } catch (ReflectiveOperationException | IllegalArgumentException | LinkageError ignored) {
            }
        }
        return new Invocation(false, null);
    }

    private static boolean accepts(Method method, Object[] arguments) {
        Class<?>[] parameters = method.getParameterTypes();
        if (parameters.length != arguments.length) return false;
        for (int i = 0; i < parameters.length; i++) {
            Object argument = arguments[i];
            if (argument == null) {
                if (parameters[i].isPrimitive()) return false;
            } else if (parameters[i].isPrimitive()) {
                if (!primitiveWrapper(parameters[i]).isInstance(argument)) return false;
            } else if (!parameters[i].isInstance(argument)) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> primitiveWrapper(Class<?> primitive) {
        if (primitive == boolean.class) return Boolean.class;
        if (primitive == byte.class) return Byte.class;
        if (primitive == short.class) return Short.class;
        if (primitive == int.class) return Integer.class;
        if (primitive == long.class) return Long.class;
        if (primitive == float.class) return Float.class;
        if (primitive == double.class) return Double.class;
        if (primitive == char.class) return Character.class;
        return Void.class;
    }

    private static TaskHandle handle(Object task) {
        if (task == null) return () -> { };
        if (task instanceof BukkitTask bukkitTask) return bukkitTask::cancel;
        return () -> invoke(task, "cancel");
    }

    private record Invocation(boolean invoked, Object result) {}
}
