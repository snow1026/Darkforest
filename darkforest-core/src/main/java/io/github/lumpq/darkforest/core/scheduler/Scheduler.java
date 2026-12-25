package io.github.lumpq.darkforest.core.scheduler;

import io.github.lumpq.darkforest.core.snow.SnowSupport;
import io.github.lumpq.darkforest.core.snow.SnowTasks;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** 작업 예약 진입점입니다. SnowLibrary가 있으면 그 스케줄러를, 없으면 Bukkit 스케줄러를 사용합니다. */
public final class Scheduler {
    @FunctionalInterface
    public interface TaskHandle {
        void cancel();
    }

    private Scheduler() {}

    public static int currentTick() {
        return Bukkit.getCurrentTick();
    }

    public static List<String> onlinePlayerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
    }

    public static TaskHandle runGlobal(Plugin owner, Runnable action) {
        if (SnowSupport.available(owner)) return SnowTasks.run(owner, action);
        return Bukkit.getScheduler().runTask(owner, action)::cancel;
    }

    public static TaskHandle runGlobalLater(Plugin owner, Runnable action, long delay) {
        if (SnowSupport.available(owner)) return SnowTasks.runLater(owner, action, delay);
        return Bukkit.getScheduler().runTaskLater(owner, action, delay)::cancel;
    }

    public static TaskHandle runGlobalTimer(Plugin owner, Runnable action, long delay, long period) {
        if (SnowSupport.available(owner)) return SnowTasks.runTimer(owner, action, delay, period);
        return Bukkit.getScheduler().runTaskTimer(owner, action, delay, period)::cancel;
    }

    public static void runAsync(Plugin owner, Runnable action) {
        if (SnowSupport.available(owner)) SnowTasks.runAsync(owner, action);
        else Bukkit.getScheduler().runTaskAsynchronously(owner, action);
    }

    public static TaskHandle runEntity(Plugin owner, Entity entity, Runnable action) {
        return runEntity(owner, entity, action, () -> { });
    }

    /**
     * 다음 틱에 엔티티 작업을 실행합니다. 그사이 엔티티가 사라졌으면 {@code retired}를 대신 실행합니다.
     *
     * <p>Paper에서는 모든 엔티티가 메인 스레드에 있으므로 전역 스케줄러를 사용합니다. 엔티티 스케줄러는 엔티티가 제거되면
     * 작업을 버리고, SnowLibrary의 Paper 구현은 {@code retired}를 호출하지 않아 뒷정리가 누락될 수 있습니다.
     */
    public static TaskHandle runEntity(Plugin owner, Entity entity, Runnable action, Runnable retired) {
        if (!entity.isValid()) {
            retired.run();
            return () -> { };
        }
        return runGlobal(owner, () -> {
            if (entity.isValid()) action.run();
            else retired.run();
        });
    }

    public static void runEntityLater(Plugin owner, Entity entity, Runnable action, long delay) {
        if (!entity.isValid()) return;
        runGlobalLater(owner, () -> {
            if (entity.isValid()) action.run();
        }, delay);
    }

    public static void runFor(Plugin owner, CommandSender sender, Runnable action) {
        if (sender instanceof Player player) runEntity(owner, player, action);
        else runGlobal(owner, action);
    }
}
