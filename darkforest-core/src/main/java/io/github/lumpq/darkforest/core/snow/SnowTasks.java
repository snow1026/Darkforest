package io.github.lumpq.darkforest.core.snow;

import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import org.bukkit.plugin.Plugin;

/** SnowLibrary 스케줄러로 작업을 실행합니다. */
public final class SnowTasks {
    private SnowTasks() {}

    public static Scheduler.TaskHandle run(Plugin owner, Runnable action) {
        return SnowScheduler.of(owner).global().run(action)::cancel;
    }

    public static Scheduler.TaskHandle runLater(Plugin owner, Runnable action, long delay) {
        return SnowScheduler.of(owner).global().runLater(delay, action)::cancel;
    }

    public static Scheduler.TaskHandle runTimer(Plugin owner, Runnable action, long delay, long period) {
        return SnowScheduler.of(owner).global().runTimer(delay, period, task -> action.run())::cancel;
    }

    public static void runAsync(Plugin owner, Runnable action) {
        SnowScheduler.of(owner).async().run(action);
    }
}
