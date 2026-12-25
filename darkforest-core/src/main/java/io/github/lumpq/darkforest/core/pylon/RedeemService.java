package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import io.github.lumpq.darkforest.pylon.event.PylonRedeemEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 적에게 잃은 파일런을 구성원 추방의 대가로 다시 얻습니다. 파일런 메뉴와 /darkforest redeem 이 함께 사용합니다. */
public final class RedeemService {
    private final DarkforestImpl darkforest;
    private final PylonService pylons;
    private final FamilyService families;
    /** 첫 번째 확인을 누른 플레이어 → 확인이 끝나는 시각 */
    private final Map<UUID, Long> confirming = new ConcurrentHashMap<>();
    private final Set<String> working = ConcurrentHashMap.newKeySet();

    RedeemService(DarkforestImpl darkforest, PylonService pylons) {
        this.darkforest = darkforest;
        this.pylons = pylons;
        this.families = darkforest.familyService();
    }

    public int expelCount() { return Math.max(0, pylons.config().getInt("pylon.redeem.expel-members", 1)); }

    boolean confirming(Player player) { return confirming.getOrDefault(player.getUniqueId(), 0L) >= System.currentTimeMillis(); }

    private boolean needsLoss() { return pylons.config().getBoolean("pylon.redeem.require-loss", true); }

    /** @return 다시 얻을 수 없는 이유(메시지 키). 얻을 수 있으면 null */
    private String refusal(Player player, FamilyData family) {
        if (!pylons.feature(PylonFeature.REDEEM)) return "redeem-disabled";
        if (!pylons.enabled()) return "not-running";
        if (family == null) return "no-family";
        if (pylons.config().getBoolean("pylon.redeem.leader-only", true) && !families.isLeader(player.getUniqueId())) return "leader-only";
        if (needsLoss() && pylons.lost(family.familyName()) == 0) return "redeem-none";
        if (pylons.config().getBoolean("pylon.redeem.only-without-pylon", false) && !pylons.of(family.familyName()).isEmpty()) return "redeem-has-pylon";
        return family.members().size() < expelCount() ? "redeem-no-member" : null;
    }

    // ------------------------------------------------------------ 투표로 정하기
    /** 추방할 사람을 투표로 정하는지. 고를 여지가 없으면 바로 추방 */
    private boolean votes(FamilyData family) {
        return pylons.config().getString("pylon.redeem.method", "vote").equalsIgnoreCase("vote") && darkforest.votes() != null && darkforest.votes().enabled("redeem") && expelCount() > 0 && family.members().size() > expelCount();
    }

    /** @return 투표를 시작할 수 없는 이유. 시작할 수 있으면 null */
    public String voteRefusal(FamilyData family) {
        String key = !pylons.feature(PylonFeature.REDEEM) || expelCount() == 0 ? "redeem-disabled" : !pylons.enabled() ? "not-running" : needsLoss() && pylons.lost(family.familyName()) == 0 ? "redeem-none"
                : pylons.config().getBoolean("pylon.redeem.only-without-pylon", false) && !pylons.of(family.familyName()).isEmpty() ? "redeem-has-pylon" : family.members().size() < expelCount() ? "redeem-no-member" : null;
        return key == null ? null : io.github.lumpq.darkforest.core.text.Mini.plain(pylons.notice().text(key, Var.text("count", expelCount())));
    }

    /**
     * 투표로 정해진 사람을 추방하고 파일런을 줌. 비동기 스레드에서 호출
     *
     * @return 하지 못한 이유. 했으면 null
     */
    public String byVote(String familyName, List<String> expelled) {
        FamilyData family = families.store().byName(familyName);
        if (family == null) return "가문을 찾을 수 없습니다.";
        String refusal = voteRefusal(family);
        if (refusal != null) return refusal;
        if (!working.add(PylonService.key(familyName))) return "이미 처리하고 있습니다.";
        try {
            io.github.lumpq.darkforest.core.family.Identity leader = family.leader() == null ? null : families.identity(family.leader());
            Player online = leader == null ? null : Bukkit.getPlayer(leader.uniqueId());
            return redeem(online, family, expelled) ? null : io.github.lumpq.darkforest.core.text.Mini.plain(pylons.notice().text("redeem-failed"));
        } finally {
            working.remove(PylonService.key(familyName));
        }
    }

    /** 처음에는 안내만 하고, 정해진 시간 안에 다시 실행하면 확정 */
    public void use(Player player) {
        FamilyData family = families.familyOf(player.getUniqueId());
        Var vars = Var.all(Var.text("count", expelCount()), Var.text("lost", family == null ? 0 : pylons.lost(family.familyName())),
                Var.text("seconds", pylons.config().getInt("pylon.redeem.confirm-seconds", 15)));
        String refusal = refusal(player, family);
        if (refusal != null) {
            pylons.notice().send(player, refusal, vars);
            return;
        }
        int seconds = pylons.config().getInt("pylon.redeem.confirm-seconds", 15);
        long now = System.currentTimeMillis();
        Long until = confirming.remove(player.getUniqueId());
        if (seconds > 0 && (until == null || until < now)) {
            confirming.put(player.getUniqueId(), now + seconds * 1000L);
            pylons.notice().send(player, votes(family) ? "redeem-confirm-vote" : "redeem-confirm", vars);
            return;
        }
        if (votes(family)) {
            var result = darkforest.votes().start(pylons.nameOf(player), "redeem", "");
            io.github.lumpq.darkforest.core.text.Reply.result(player, result.ok(), result.message());
            return;
        }
        List<String> members = new ArrayList<>(family.members());
        Collections.shuffle(members);
        List<String> expelled = List.copyOf(members.subList(0, expelCount()));
        PylonRedeemEvent event = new PylonRedeemEvent(player, family.familyName(), expelled);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !working.add(PylonService.key(family.familyName()))) return;
        Scheduler.runAsync(darkforest.plugin(), () -> {
            try {
                redeem(player, family, expelled);
            } finally {
                working.remove(PylonService.key(family.familyName()));
            }
        });
    }

    /** @param player 파일런을 받을 사람. 접속하지 않았으면 null이며 리더가 다음에 접속할 때 지급 */
    private boolean redeem(Player player, FamilyData family, List<String> expelled) {
        String name = family.familyName();
        if (needsLoss() && !pylons.takeLoss(name)) return false;
        List<Player> online = families.online(family); // 추방되는 사람에게도 알림
        List<String> done = new ArrayList<>();
        for (String member : expelled) if (families.removeMember(name, member).ok()) done.add(member);
        if (done.size() < expelled.size()) { // 그사이 구성원이 바뀜. 이미 나간 사람은 되돌리고 취소
            for (String member : done) families.addMember(name, member);
            if (needsLoss()) pylons.addLoss(name);
            if (player != null) pylons.notice().send(List.of(player), "redeem-failed");
            return false;
        }
        Var[] vars = {Var.text("player", String.join(", ", expelled)), Var.text("family", name), Var.text("leader", player == null ? String.valueOf(family.leader()) : pylons.nameOf(player))};
        if (!expelled.isEmpty()) pylons.notice().send(online, "redeemed", vars);
        families.notifyDiscord(family, pylons.notice().discord("redeemed", vars));
        pylons.record(name, "redeemed", String.join(", ", expelled), "", "");
        int amount = Math.max(1, pylons.config().getInt("pylon.redeem.amount", 1));
        if (player != null) pylons.supply(player, amount);
        else pylons.owe(name, amount);
        return true;
    }
}
