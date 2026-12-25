package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 플레이어 한 명의 정보를 명령어와 관리자 화면이 함께 쓰는 줄로 만듭니다. */
final class PlayerReport {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    /** @param lines 이름 → 값. 색 없는 글자 */
    record Section(String title, List<Map.Entry<String, String>> lines) {}

    private final DarkforestImpl darkforest;

    PlayerReport(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    /** 마인크래프트 이름이나 등록 이름으로 찾음. 없으면 null */
    UUID find(String name) {
        UUID id = darkforest.records().find(name);
        if (id != null || darkforest.familyService() == null) return id;
        Identity identity = darkforest.familyService().identity(name);
        return identity == null ? null : identity.uniqueId();
    }

    String name(UUID id) {
        PlayerRecords.Info info = darkforest.records().of(id);
        if (info != null && !info.name().isEmpty()) return info.name();
        Identity identity = darkforest.familyService() == null ? null : darkforest.familyService().identity(id);
        return identity == null ? id.toString() : identity.minecraftName();
    }

    static String when(long time) { return time <= 0 ? "-" : TIME.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())); }

    List<Section> of(UUID id) {
        List<Section> out = new ArrayList<>();
        PlayerRecords.Info info = darkforest.records().of(id);
        Player online = Bukkit.getPlayer(id);

        List<Map.Entry<String, String>> basic = new ArrayList<>();
        basic.add(Map.entry("상태", online != null ? "접속 중 (" + online.getPing() + "ms)" : "접속 종료"));
        if (info != null) {
            basic.add(Map.entry("처음 접속", when(info.firstSeen())));
            basic.add(Map.entry("마지막 접속", when(info.lastJoin()) + (online == null ? " ~ " + when(info.lastQuit()) : "")));
            basic.add(Map.entry("접속 시간", Durations.format(Duration.ofMillis(info.played(online != null)))));
        }
        AuthUser user = darkforest.auth() == null ? null : darkforest.auth().store().byUuid(id);
        if (user != null) basic.add(Map.entry("등록 이름", user.userName() + (user.discordName() == null || user.discordName().isBlank() ? "" : " (Discord: " + user.discordName() + ")")));
        out.add(new Section("기본", basic));

        List<Map.Entry<String, String>> game = new ArrayList<>();
        FamilyData family = darkforest.familyService() == null ? null : darkforest.familyService().familyOf(id);
        game.add(Map.entry("가문", family == null ? "없음" : family.familyName() + (darkforest.familyService().isLeader(id) ? " (리더)" : " (구성원)")));
        if (darkforest.gameService() != null) game.add(Map.entry("사망 제한", darkforest.gameService().waitingForPylon(id) ? "가문의 파일런을 기다리는 중"
                : darkforest.gameService().remaining(id) > 0 ? io.github.lumpq.darkforest.core.team.GameService.format(darkforest.gameService().remaining(id)) + " 남음" : "없음"));
        if (info != null) {
            game.add(Map.entry("이번 게임", "처치 " + info.gameKills() + ", 사망 " + info.gameDeaths()));
            game.add(Map.entry("전체", "처치 " + info.kills() + ", 사망 " + info.deaths()));
        }
        out.add(new Section("게임", game));
        if (info == null) return out;

        List<Map.Entry<String, String>> mining = new ArrayList<>();
        Map<String, Integer> recent = darkforest.mining().recent(id);
        int total = recent.getOrDefault("", 0);
        info.mined().forEach((ore, amount) -> mining.add(Map.entry(ore(ore), "모두 " + amount + "개, 최근 " + recent.getOrDefault(ore, 0) + "개" + (total == 0 ? "" : " / 캔 블록 " + total + "개"))));
        mining.add(Map.entry("의심 알림", info.suspicions() + "번"));
        out.add(new Section("채굴", mining));

        List<Map.Entry<String, String>> fights = new ArrayList<>();
        for (PlayerRecords.Fight fight : info.fights().stream().limit(10).toList()) fights.add(Map.entry(when(fight.time()), fight.kind().equals("kill") ? "처치: " + fight.other() : "사망: " + fight.other()));
        if (!fights.isEmpty()) out.add(new Section("최근 전투", fights));
        return out;
    }

    private String ore(String rule) { return darkforest.plugin().getConfig().getString("admin.suspicion.mining.rules." + rule + ".name", rule); }
}
