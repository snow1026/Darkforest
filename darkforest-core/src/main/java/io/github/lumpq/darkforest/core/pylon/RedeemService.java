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

    int expelCount() { return Math.max(0, pylons.config().getInt("pylon.redeem.expel-members", 1)); }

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
            pylons.notice().send(player, "redeem-confirm", vars);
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

    private void redeem(Player player, FamilyData family, List<String> expelled) {
        String name = family.familyName();
        if (needsLoss() && !pylons.takeLoss(name)) return;
        List<Player> online = families.online(family); // 추방되는 사람에게도 알림
        List<String> done = new ArrayList<>();
        for (String member : expelled) if (families.removeMember(name, member).ok()) done.add(member);
        if (done.size() < expelled.size()) { // 그사이 구성원이 바뀜. 이미 나간 사람은 되돌리고 취소
            for (String member : done) families.addMember(name, member);
            if (needsLoss()) pylons.addLoss(name);
            pylons.notice().send(List.of(player), "redeem-failed");
            return;
        }
        Var[] vars = {Var.text("player", String.join(", ", expelled)), Var.text("family", name), Var.text("leader", pylons.nameOf(player))};
        if (!expelled.isEmpty()) pylons.notice().send(online, "redeemed", vars);
        families.notifyDiscord(family, pylons.notice().discord("redeemed", vars));
        pylons.record(name, "redeemed", String.join(", ", expelled), "", "");
        pylons.supply(player, Math.max(1, pylons.config().getInt("pylon.redeem.amount", 1)));
    }
}
