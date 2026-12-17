package io.github.lumpq.darkforest.game.ender;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.game.nether.Schedule;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** 엔드가 지금 열려 있는지 판단하고, 드래곤 처치 후 폐쇄 상태를 data.yml에 저장 */
public final class EndAccess {

    public enum State { OPEN, SCHEDULE_CLOSED, DRAGON_CLOSED }

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Darkforest plugin;
    private final File dataFile;
    private final YamlConfiguration data;

    private ZoneId zone = ZoneId.systemDefault();
    private boolean scheduleEnabled;
    private List<Schedule> schedules = List.of();

    public EndAccess(Darkforest plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
        this.data = YamlConfiguration.loadConfiguration(dataFile);
        reload();
    }

    public void reload() {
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
    }

    public State state() {
        if (data.getBoolean("dragon-closed", false)) return State.DRAGON_CLOSED;
        if (!scheduleEnabled || schedules.isEmpty()) return State.OPEN;
        ZonedDateTime now = ZonedDateTime.now(zone);
        for (Schedule s : schedules) {
            if (s.isOpen(now)) return State.OPEN;
        }
        return State.SCHEDULE_CLOSED;
    }

    public String nextOpeningText() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        Optional<ZonedDateTime> next = schedules.stream()
                .map(s -> s.nextStart(now))
                .flatMap(Optional::stream)
                .min(Comparator.naturalOrder());
        return next.map(t -> t.format(FMT)).orElse("없음");
    }

    /** 드래곤 처치 후 delay 뒤에 폐쇄 (재시작해도 유지) */
    void scheduleDragonClose(Duration delay) {
        if (delay.isZero() || delay.isNegative()) {
            data.set("close-at", null);
            data.set("dragon-closed", true);
        } else {
            data.set("close-at", System.currentTimeMillis() + delay.toMillis());
        }
        save();
    }

    public void clearDragonClosed() {
        data.set("dragon-closed", null);
        data.set("close-at", null);
        save();
    }

    public long closeAtMillis() {
        return data.getLong("close-at", 0L);
    }

    /** 1초마다 호출 */
    public void tick() {
        long at = data.getLong("close-at", 0L);
        if (at > 0 && System.currentTimeMillis() >= at) {
            data.set("close-at", null);
            data.set("dragon-closed", true);
            save();
            for (org.bukkit.entity.Player player : Bukkit.getOnlinePlayers()) {
                PlatformScheduler.runEntity(player, () -> {
                    if (player.getWorld().getEnvironment() == World.Environment.THE_END) {
                        plugin.send(player, "end-closed-now");
                    }
                });
            }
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
