package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

/** 가문 가입 여부에 따른 접속 제한과, 인증을 껐을 때의 이름·스킨 적용 */
public final class FamilyListener implements Listener {
    private final DarkforestImpl darkforest;
    private final FamilyService families;

    public FamilyListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.families = darkforest.familyService();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || !families.requiresMembership()) return;
        if (FamilySettings.from(darkforest.plugin().getConfig()).bypassOps() && Bukkit.getOfflinePlayer(event.getUniqueId()).isOp()) return;
        FamilyData family;
        if (families.linked()) {
            Identity identity = families.identity(event.getUniqueId());
            family = identity == null ? null : families.store().containing(identity.name());
        } else {
            // 이름을 바꾼 플레이어는 접속한 뒤에야 가문 파일의 이름이 바뀌므로 이전 이름으로도 확인
            Identity known = families.players().byUuid(event.getUniqueId());
            family = families.store().containing(event.getName());
            if (family == null && known != null) family = families.store().containing(known.name());
        }
        if (family == null) {
            darkforest.platform().disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_WHITELIST, darkforest.plugin().getConfig()
                    .getString("family.messages.membership-required", "<red>가문에 가입된 사용자만 접속할 수 있습니다."));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoinFirst(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String before = families.players().remember(player.getUniqueId(), player.getName());
        if (before != null && !families.linked()) families.renamed(before, player.getName());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        if (families.linked() || !families.enabled()) return; // 인증을 켜면 AuthListener가 처리
        Player player = event.getPlayer();
        Identity identity = families.identity(player.getUniqueId());
        if (identity == null) return;
        if (FamilySettings.from(darkforest.plugin().getConfig()).applyDisplayName() && families.store().containing(identity.name()) != null) {
            String name = families.displayName(identity.name());
            darkforest.platform().playerName(player, name);
            darkforest.platform().listName(player, name);
        }
        families.applyLeaderSkin(player, identity);
    }
}
