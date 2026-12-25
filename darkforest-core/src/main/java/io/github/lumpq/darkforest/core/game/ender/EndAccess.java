package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.game.nether.Schedule;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.end.EndState;
import io.github.lumpq.darkforest.end.event.EndStateChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.DragonBattle;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** 엔드가 지금 열려 있는지 판단하고, 드래곤 처치 후 폐쇄 상태를 data.yml에 저장 */
public final class EndAccess {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final File dataFile;
    private final YamlConfiguration data;

    private ZoneId zone = ZoneId.systemDefault();
    private boolean scheduleEnabled;
    private List<Schedule> schedules = List.of();
    private EndState last;

    public EndAccess(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
        reload();
    }

    public synchronized void reload() {
        var cfg = plugin.getConfig();
        try {
            zone = ZoneId.of(cfg.getString("end-access.timezone", "Asia/Seoul"));
        } catch (Exception e) {
            zone = ZoneId.systemDefault();
            plugin.getLogger().warning("timezone 이 잘못되어 서버 기본 시간대를 사용합니다.");
        }
        scheduleEnabled = cfg.getBoolean("end-access.enabled", true);
        var list = new ArrayList<Schedule>();
        for (var m : cfg.getMapList("end-access.schedules")) {
            try {
                Schedule.parse(m, zone).ifPresent(list::add);
            } catch (Exception e) {
                plugin.getLogger().warning("잘못된 스케줄 무시: " + m + " (" + e.getMessage() + ")");
            }
        }
        schedules = List.copyOf(list);
        if (data.getBoolean("dragon-closed", false) && !data.contains("reopen-at")) {
            data.set("reopen-at", nextOpening(ZonedDateTime.now(zone))
                    .map(t -> t.toInstant().toEpochMilli()).orElse(0L));
            data.set("reset-pending", true);
            save();
        }
    }

    public synchronized EndState state() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        if (data.getLong("manual-open-until", 0L) > now.toInstant().toEpochMilli()) return EndState.OPEN;
        if (data.getBoolean("dragon-closed", false)) {
            long reopenAt = data.getLong("reopen-at", 0L);
            if (reopenAt <= 0L || now.toInstant().toEpochMilli() < reopenAt) return EndState.DRAGON_CLOSED;
        }
        return isScheduledOpen(now) ? EndState.OPEN : EndState.SCHEDULE_CLOSED;
    }

    public synchronized Optional<Instant> nextOpening() {
        return nextOpening(ZonedDateTime.now(zone)).map(ZonedDateTime::toInstant);
    }

    public synchronized String nextOpeningText() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        Optional<ZonedDateTime> next = nextOpening(now);
        return next.map(t -> t.format(FMT)).orElse("없음");
    }

    private boolean isScheduledOpen(ZonedDateTime now) {
        if (!scheduleEnabled || schedules.isEmpty()) return true;
        return schedules.stream().anyMatch(schedule -> schedule.isOpen(now));
    }

    private Optional<ZonedDateTime> nextOpening(ZonedDateTime now) {
        return schedules.stream()
                .map(schedule -> schedule.nextStart(now))
                .flatMap(Optional::stream)
                .min(Comparator.naturalOrder());
    }

    /** 드래곤 처치 후 delay 뒤에 폐쇄 (재시작해도 유지) */
    synchronized void scheduleDragonClose(Duration delay) {
        ZonedDateTime now = ZonedDateTime.now(zone);
        ZonedDateTime closesAt = now.plus(delay.isNegative() ? Duration.ZERO : delay);
        Optional<ZonedDateTime> next = nextOpening(now);
        if (next.isPresent() && next.get().isBefore(closesAt)) next = nextOpening(closesAt);
        data.set("reopen-at", next.map(t -> t.toInstant().toEpochMilli()).orElse(0L));
        data.set("reset-pending", true);
        if (delay.isZero() || delay.isNegative()) {
            data.set("close-at", null);
            data.set("dragon-closed", true);
        } else {
            data.set("close-at", System.currentTimeMillis() + delay.toMillis());
        }
        save();
    }

    public synchronized void clearDragonClose() {
        data.set("dragon-closed", null);
        data.set("close-at", null);
        data.set("reopen-at", null);
        data.set("reset-pending", null);
        save();
    }

    public synchronized void open() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        Optional<ZonedDateTime> next = nextOpening(now);
        data.set("manual-open-until", next.map(t -> t.toInstant().toEpochMilli()).orElse(Long.MAX_VALUE));
        data.set("dragon-closed", null);
        data.set("close-at", null);
        data.set("reopen-at", null);
        resetDragonBattle();
        data.set("reset-pending", null);
        save();
    }

    public synchronized long closeAtMillis() {
        return data.getLong("close-at", 0L);
    }

    /** 상태가 바뀌었으면 이벤트를 알림. 1초마다 전역 작업에서 호출 */
    public void tick() {
        update();
        EndState current = state();
        EndState before = last;
        last = current;
        if (before != null && before != current) Bukkit.getPluginManager().callEvent(new EndStateChangeEvent(before, current));
    }

    private synchronized void update() {
        long at = data.getLong("close-at", 0L);
        if (at > 0 && System.currentTimeMillis() >= at) {
            data.set("close-at", null);
            data.set("dragon-closed", true);
            save();
            for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers()) {
                Scheduler.runEntity(plugin, player, () -> {
                    if (player.getWorld().getEnvironment() == World.Environment.THE_END) {
                        darkforest.send(player, "end-closed-now");
                    }
                });
            }
        }
        long reopenAt = data.getLong("reopen-at", 0L);
        if (data.getBoolean("dragon-closed", false) && reopenAt > 0L
                && System.currentTimeMillis() >= reopenAt && isScheduledOpen(ZonedDateTime.now(zone))) {
            if (data.getBoolean("reset-pending", false)) resetDragonBattle();
            data.set("dragon-closed", null);
            data.set("close-at", null);
            data.set("reopen-at", null);
            data.set("reset-pending", null);
            save();
        }
    }

    private void resetDragonBattle() {
        for (World world : Bukkit.getWorlds()) {
            if (world.getEnvironment() != World.Environment.THE_END) continue;
            Scheduler.runAt(plugin, new Location(world, 0, 64, 0), () -> {
                DragonBattle battle = world.getEnderDragonBattle();
                if (battle != null && battle.hasBeenPreviouslyKilled()
                        && (battle.getEnderDragon() == null || battle.getEnderDragon().isDead())) {
                    battle.initiateRespawn();
                }
            });
        }
    }

    private void save() {
        try {
            data.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("data.yml 저장 실패: " + e.getMessage());
        }
    }
}
