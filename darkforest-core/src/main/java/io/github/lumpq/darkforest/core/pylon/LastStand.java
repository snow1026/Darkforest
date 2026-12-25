package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.text.Var;
import org.bukkit.Bukkit;

import java.time.Duration;
import java.util.List;

/**
 * 마지막 저항. 파일런 강화를 끝까지 올린 가문이 적에게 파일런을 잃어 정해진 수만 남으면 잠시 강해집니다.
 * 설정은 pylon.yml 의 pylon.last-stand, 해금은 강화 항목의 last-stand 효과입니다.
 */
public final class LastStand {
    static final String EFFECT = "last-stand";

    /** pylon/state.json 에 저장하는 상태. 시각은 게임 안의 시각(일시정지하면 멈춤) */
    static final class Stand {
        long until;
        /** 이 시각까지 적이 파일런을 부술 수 없음 */
        long guardUntil;
        long readyAt;
    }

    private final DarkforestImpl darkforest;
    private final PylonService pylons;

    LastStand(DarkforestImpl darkforest, PylonService pylons) {
        this.darkforest = darkforest;
        this.pylons = pylons;
    }

    private long millis(String key, String fallback) { return Durations.parse(pylons.config().getString("pylon.last-stand." + key, fallback), Duration.ZERO).toMillis(); }
    private long now() { return darkforest.gameService().clock(); }

    private Stand of(String family) {
        synchronized (pylons.state()) {
            return pylons.state().stands.get(PylonService.key(family));
        }
    }

    public boolean unlocked(String family) { return pylons.upgrades().number(family, EFFECT) > 0; }

    public boolean active(String family) {
        Stand stand = of(family);
        return stand != null && stand.until > now();
    }

    boolean guarded(String family) {
        Stand stand = of(family);
        return stand != null && stand.guardUntil > now();
    }

    /** 남은 시간. 발동 중이 아니면 0 */
    public long left(String family) {
        Stand stand = of(family);
        return stand == null ? 0 : Math.max(0, stand.until - now());
    }

    /** 다시 발동할 수 있을 때까지 남은 시간 */
    public long cooldown(String family) {
        Stand stand = of(family);
        return stand == null ? 0 : Math.max(0, stand.readyAt - now());
    }

    boolean everywhere() { return pylons.config().getBoolean("pylon.last-stand.everywhere", false); }
    List<String> effects(String family, String kind) { return active(family) ? pylons.config().getStringList("pylon.last-stand." + kind) : List.of(); }

    /** 적에게 파일런을 잃은 직후에 호출 */
    void lost(String family, String attacker) {
        int left = pylons.of(family).size();
        if (left == 0 || left > Math.max(1, pylons.config().getInt("pylon.last-stand.pylons-left", 1)) || !unlocked(family)) return;
        long now = now();
        long duration = Math.max(1000, millis("duration", "10m"));
        synchronized (pylons.state()) {
            Stand stand = pylons.state().stands.computeIfAbsent(PylonService.key(family), key -> new Stand());
            if (stand.until > now || stand.readyAt > now) return;
            stand.until = now + duration;
            stand.guardUntil = now + Math.min(duration, millis("protect", "1m"));
            stand.readyAt = stand.until + millis("cooldown", "12h");
        }
        pylons.save();
        FamilyData data = darkforest.familyService().store().byName(family);
        if (data == null) return;
        Var[] vars = {Var.text("family", data.familyName()), Var.text("attacker", attacker), Var.text("time", GameService.format(duration)), Var.text("protect", GameService.format(millis("protect", "1m")))};
        pylons.alert(data, "last-stand", vars);
        pylons.record(data.familyName(), "last-stand", "", attacker, "");
        FamilyData enemy = darkforest.familyService().store().byName(attacker);
        if (pylons.config().getBoolean("pylon.last-stand.broadcast", false)) pylons.notice().send(Bukkit.getOnlinePlayers(), "last-stand-enemy", vars);
        else if (enemy != null) pylons.notice().send(darkforest.familyService().online(enemy), "last-stand-enemy", vars);
    }

    /** 파일런 검사 주기마다 호출. 끝난 것을 알림 */
    void tick() {
        long now = now();
        List<String> ended;
        synchronized (pylons.state()) {
            ended = pylons.state().stands.entrySet().stream().filter(entry -> entry.getValue().until > 0 && entry.getValue().until <= now).map(java.util.Map.Entry::getKey).toList();
            for (String key : ended) pylons.state().stands.get(key).until = 0;
        }
        if (ended.isEmpty()) return;
        pylons.save();
        for (String key : ended) {
            FamilyData family = darkforest.familyService().store().byName(key);
            if (family != null) pylons.alert(family, "last-stand-ended", Var.text("family", family.familyName()));
        }
    }

    /** 게임을 멈춘 만큼 미룸. state 를 잠근 상태에서 호출 */
    void delay(long from, long length) {
        for (Stand stand : pylons.state().stands.values()) {
            if (stand.until > from) stand.until += length;
            if (stand.guardUntil > from) stand.guardUntil += length;
            if (stand.readyAt > from) stand.readyAt += length;
        }
    }
}
