package io.github.lumpq.darkforest.core.scheduler;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.scheduler.SnowScheduler;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** SnowLib 스케줄러 위의 얇은 진입점입니다. 엔티티와 위치 작업은 Folia에서 소유 region의 스레드로 보냅니다. */
public final class Scheduler {
    private Scheduler() {}

    /** 재사용 대기시간 계산에 쓰는 시각. 서버 틱은 Folia에서 region마다 달라 실제 시간을 틱 단위로 환산함 */
    public static int currentTick() {
        return (int) (System.nanoTime() / 50_000_000L & Integer.MAX_VALUE);
    }

    public static SnowTask runGlobal(Plugin owner, Runnable action) {
        return SnowScheduler.of(owner).global().run(action);
    }

    public static SnowTask runGlobalLater(Plugin owner, Runnable action, long delay) {
        return SnowScheduler.of(owner).global().runLater(delay, action);
    }

    public static SnowTask runGlobalTimer(Plugin owner, Runnable action, long delay, long period) {
        return SnowScheduler.of(owner).global().runTimer(delay, period, task -> action.run());
    }

    public static void runAsync(Plugin owner, Runnable action) {
        SnowScheduler.of(owner).async().run(action);
    }

    public static void runAt(Plugin owner, Location location, Runnable action) {
        SnowScheduler.of(owner).region(location).run(action);
    }

    public static SnowTask runEntity(Plugin owner, Entity entity, Runnable action) {
        return runEntity(owner, entity, action, () -> { });
    }

    /**
     * 엔티티를 소유한 스레드에서 작업을 실행합니다. 그 전에 엔티티가 사라졌으면 {@code retired}를 대신 실행합니다.
     *
     * <p>SnowLib 1.0.0의 Paper·Spigot 구현은 {@code retired}를 호출하지 않습니다. 두 플랫폼에서는 모든 엔티티가
     * 메인 스레드에 있으므로 전역 작업에서 직접 확인합니다.
     */
    public static SnowTask runEntity(Plugin owner, Entity entity, Runnable action, Runnable retired) {
        if (Snow.get().platform().isFolia()) {
            return SnowScheduler.of(owner).entity(entity, retired).run(action);
        }
        return runGlobal(owner, () -> {
            if (entity.isValid()) action.run();
            else retired.run();
        });
    }

    public static void runEntityLater(Plugin owner, Entity entity, Runnable action, long delay) {
        SnowScheduler.of(owner).entity(entity).runLater(delay, () -> {
            if (entity.isValid()) action.run();
        });
    }

    /** 죽어서 부활 화면에 있는 플레이어에게도 실행 */
    public static void runPlayerLater(Plugin owner, Player player, Runnable action, long delay) {
        SnowScheduler.of(owner).entity(player).runLater(delay, () -> {
            if (player.isOnline()) action.run();
        });
    }

    /** 이미 소유한 스레드면 바로, 아니면 예약해서 실행 */
    public static void runOwned(Plugin owner, Entity entity, Runnable action) {
        SnowScheduler.of(owner).runOwned(entity, action);
    }

    public static void runFor(Plugin owner, CommandSender sender, Runnable action) {
        if (sender instanceof Player player) runEntity(owner, player, action);
        else runGlobal(owner, action);
    }

    public static void teleport(Plugin owner, Entity entity, Location destination) {
        SnowScheduler.of(owner).teleport(entity, destination);
    }
}
