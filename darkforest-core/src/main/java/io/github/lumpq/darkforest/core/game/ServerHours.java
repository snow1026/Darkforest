package io.github.lumpq.darkforest.core.game;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.game.nether.Schedule;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 서버 운영 시간. 기본은 항상 열려 있고, world.yml의 server-hours에서 요일이나 날짜를 정하면 그 시간에만 접속할 수 있습니다. */
public final class ServerHours implements Listener {
    public static final String BYPASS = "darkforest.hours.bypass";

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final Notice notice;
    private volatile List<Schedule> schedules = List.of();
    private volatile ZoneId zone = ZoneId.systemDefault();
    private volatile DateTimeFormatter format = DateTimeFormatter.ofPattern("M월 d일 HH:mm");
    /** 이번 운영 시간에 이미 보낸 종료 예고 */
    private final Set<String> warned = new HashSet<>();
    private boolean wasOpen = true;

    public ServerHours(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.notice = new Notice(plugin, "server-hours.messages");
        reload();
    }

    private FileConfiguration config() { return plugin.getConfig(); }

    public void reload() {
        ZoneId loaded;
        try {
            loaded = ZoneId.of(config().getString("server-hours.timezone", "Asia/Seoul"));
        } catch (RuntimeException e) {
            loaded = ZoneId.systemDefault();
            plugin.getLogger().warning("[world.yml] server-hours.timezone 이 잘못되어 서버 기본 시간대를 사용합니다.");
        }
        try {
            format = DateTimeFormatter.ofPattern(config().getString("server-hours.date-format", "M월 d일 HH:mm"));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("[world.yml] server-hours.date-format 이 잘못되었습니다: " + e.getMessage());
        }
        List<Schedule> list = new ArrayList<>();
        if (scheduled()) {
            for (Map<?, ?> entry : config().getMapList("server-hours.schedules")) {
                try {
                    Schedule.parse(entry, loaded).ifPresent(list::add);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("[world.yml] server-hours 의 잘못된 일정을 무시합니다: " + entry + " (" + e.getMessage() + ")");
                }
            }
            if (list.isEmpty()) plugin.getLogger().warning("[world.yml] server-hours.mode 는 schedule 이지만 켜진 일정이 없어 항상 엽니다.");
        }
        zone = loaded;
        schedules = List.copyOf(list);
        synchronized (warned) {
            warned.clear();
        }
    }

    private boolean scheduled() { return config().getString("server-hours.mode", "always").equalsIgnoreCase("schedule"); }

    // ------------------------------------------------------------ 조회
    public boolean isOpen() { return open(schedules, ZonedDateTime.now(zone)); }

    static boolean open(List<Schedule> schedules, ZonedDateTime now) {
        return schedules.isEmpty() || schedules.stream().anyMatch(schedule -> schedule.isOpen(now));
    }

    /** 이어진 일정까지 모두 끝나는 시각. 항상 열려 있거나 이미 닫혔으면 빈 값 */
    static Optional<ZonedDateTime> closing(List<Schedule> schedules, ZonedDateTime now) {
        if (schedules.isEmpty()) return Optional.empty();
        ZonedDateTime end = now;
        for (int i = 0; i < 400; i++) {
            ZonedDateTime at = end;
            Optional<ZonedDateTime> next = schedules.stream().map(schedule -> schedule.end(at)).flatMap(Optional::stream).max(ZonedDateTime::compareTo);
            if (next.isEmpty()) return end.equals(now) ? Optional.empty() : Optional.of(end);
            end = next.get();
        }
        return Optional.empty(); // 끊기지 않고 이어짐
    }

    /** 관리자 화면과 안내에 쓰는 한 줄 */
    public String status() {
        ZonedDateTime now = ZonedDateTime.now(zone);
        if (schedules.isEmpty()) return "항상 열림";
        if (isOpen()) return "열림" + closing(schedules, now).map(end -> " (" + end.format(format) + "까지)").orElse("");
        return "닫힘 (다음 개방: " + next(now) + ")";
    }

    private String next(ZonedDateTime now) {
        return schedules.stream().map(schedule -> schedule.nextStart(now)).flatMap(Optional::stream).min(ZonedDateTime::compareTo).map(time -> time.format(format)).orElse("없음");
    }

    private boolean allowed(UUID id, String name) {
        return config().getBoolean("server-hours.bypass-ops", true) && Bukkit.getOfflinePlayer(id).isOp()
                || config().getStringList("server-hours.bypass-players").stream().anyMatch(name::equalsIgnoreCase);
    }

    private String closedMessage() { return notice.text("closed", Var.text("next", next(ZonedDateTime.now(zone)))); }

    // ------------------------------------------------------------ 적용
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || isOpen() || allowed(event.getUniqueId(), event.getName())) return;
        darkforest.platform().disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_OTHER, closedMessage());
    }

    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        if (schedules.isEmpty()) {
            wasOpen = true;
            return;
        }
        if (!isOpen()) {
            if (wasOpen) {
                wasOpen = false;
                synchronized (warned) {
                    warned.clear();
                }
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.hasPermission(BYPASS) || allowed(player.getUniqueId(), player.getName())) continue;
                Scheduler.runEntity(plugin, player, () -> darkforest.platform().kick(player, closedMessage()));
            }
            return;
        }
        wasOpen = true;
        ZonedDateTime now = ZonedDateTime.now(zone);
        Optional<ZonedDateTime> end = closing(schedules, now);
        if (end.isEmpty()) return;
        long left = Duration.between(now, end.get()).toMillis();
        for (String entry : config().getStringList("server-hours.warnings")) {
            long at = Durations.parse(entry, Duration.ZERO).toMillis();
            if (at <= 0 || left > at || left < at - 5000) continue;
            synchronized (warned) {
                if (!warned.add(entry)) continue;
            }
            notice.send(Bukkit.getOnlinePlayers(), "closing", Var.text("time", Durations.format(Duration.ofMillis(at))));
        }
    }
}
