package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.server.ServerListPingEvent;

import java.time.Duration;
import java.util.UUID;

/** 점검 모드. 켜져 있는 동안 관리자만 접속할 수 있으며, 서버를 껐다 켜도 이어집니다. */
public final class Maintenance implements Listener {
    private static final class State {
        boolean enabled;
        String reason = "";
        /** 켜면서 게임을 함께 멈췄는지. 끌 때 다시 시작함 */
        boolean paused;
        /** 접속 중이던 사람을 내보낼 시각 */
        long kickAt;
    }

    private final DarkforestImpl darkforest;
    private final Notice notice;
    private final JsonFile<State> file;
    private final State state;

    public Maintenance(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.notice = new Notice(darkforest.plugin(), "admin.maintenance.messages");
        this.file = new JsonFile<>(darkforest.plugin().getDataFolder().toPath().resolve("info/maintenance.json"), State.class, State::new, darkforest.plugin().getLogger());
        this.state = file.load();
        if (state.reason == null) state.reason = "";
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }
    public synchronized boolean enabled() { return state.enabled; }
    private synchronized Var reason() { return Var.text("reason", state.reason.isBlank() ? config().getString("admin.maintenance.default-reason", "서버 점검 중입니다.") : state.reason); }

    /** @return 이미 그 상태면 false */
    public boolean set(boolean on, String reason) {
        boolean pause = on && config().getBoolean("admin.maintenance.pause-game", true) && darkforest.gameService() != null && darkforest.gameService().running() && !darkforest.gameService().paused();
        boolean resume;
        Duration delay = Durations.parse(config().getString("admin.maintenance.kick-delay", "10s"), Duration.ofSeconds(10));
        synchronized (this) {
            if (state.enabled == on) return false;
            resume = !on && state.paused;
            state.enabled = on;
            state.reason = reason == null ? "" : reason.strip();
            state.paused = pause;
            state.kickAt = on ? System.currentTimeMillis() + delay.toMillis() : 0;
            file.save(state);
        }
        if (pause) darkforest.gameService().pause("서버 점검");
        if (resume && darkforest.gameService() != null && darkforest.gameService().paused()) darkforest.gameService().resume();
        notice.send(Bukkit.getOnlinePlayers(), on ? "started" : "ended", reason(), Var.text("time", Durations.format(delay)));
        if (darkforest.auth() != null) darkforest.auth().sendLog(notice.discord(on ? "started" : "ended", reason(), Var.text("time", Durations.format(delay))));
        return true;
    }

    /** 비동기 접속 단계에서는 권한을 읽을 수 없으므로 마지막 접속 때 관리자였는지로 확인 */
    private boolean allowed(UUID id, String name) {
        return Bukkit.getOfflinePlayer(id).isOp() || darkforest.records() != null && darkforest.records().staff(id)
                || config().getStringList("admin.maintenance.allow-players").stream().anyMatch(name::equalsIgnoreCase);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (!enabled() || event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || allowed(event.getUniqueId(), event.getName())) return;
        darkforest.platform().disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_OTHER, notice.text("kick", reason()));
    }

    @EventHandler
    public void onPing(ServerListPingEvent event) {
        String motd = config().getString("admin.maintenance.motd", "");
        if (enabled() && !motd.isBlank()) event.setMotd(SnowText.of(io.github.lumpq.darkforest.core.text.Mini.mm(motd, reason())).legacy());
    }

    /** 1초마다 전역 작업에서 호출. 기다리는 시간이 지나면 관리자가 아닌 사람을 내보냄 */
    public void tick() {
        synchronized (this) {
            if (!state.enabled || System.currentTimeMillis() < state.kickAt) return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission(Access.VIEW) || allowed(player.getUniqueId(), player.getName())) continue;
            Scheduler.runEntity(darkforest.plugin(), player, () -> darkforest.platform().kick(player, notice.text("kick", reason())));
        }
    }
}
