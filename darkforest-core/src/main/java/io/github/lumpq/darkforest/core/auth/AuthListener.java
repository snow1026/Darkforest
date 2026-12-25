package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** 미등록 플레이어 차단, 등록자의 게임 내 이름 변경 */
public final class AuthListener implements Listener {

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final AuthService auth;

    public AuthListener(DarkforestImpl darkforest, AuthService auth) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.auth = auth;
        registerNameTag();
    }

    /** 머리 위 이름표(한글 포함). */
    private void registerNameTag() {
        if (!plugin.getConfig().getBoolean("auth.rename.nametag", true)) return;
        try {
            darkforest.nameTagPackets().register(plugin, auth);
        } catch (Exception | LinkageError e) {
            plugin.getLogger().warning("이름표 기능을 켜지 못했습니다 (버전 모듈 확인): " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        AuthSettings s = auth.settings();
        if (!s.enabled()) return;

        if (auth.isDenied(event.getUniqueId())) {
            TextUtil.disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_BANNED, auth.kickMessage(event.getName()));
            return;
        }

        AuthUser user = auth.store().byUuid(event.getUniqueId());
        FamilyService families = darkforest.families();
        if (families != null && families.requiresMembership()
                && (user == null || families.store().containing(user.userName()) == null)) {
            TextUtil.disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_WHITELIST,
                    Component.text("가문에 가입된 사용자만 접속할 수 있습니다."));
            return;
        }
        if (user == null) return;

        // 마인크래프트 닉네임을 바꾼 경우 저장 정보 갱신
        if (!user.minecraftName().equalsIgnoreCase(event.getName())
                && !event.getName().equalsIgnoreCase(user.userName())) {
            try {
                auth.store().save(user.withMinecraftName(event.getName()));
            } catch (Exception e) {
                plugin.getLogger().warning("[Darkforest] 마인크래프트 닉네임 갱신 실패: " + e.getMessage());
            }
        }

    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        AuthSettings s = auth.settings();
        if (!s.enabled()) return;
        Player player = event.getPlayer();
        AuthUser user = auth.store().byUuid(player.getUniqueId());
        if (user == null) return;

        if (s.renameMinecraft()) {
            // 한글 등 프로필에 쓸 수 없는 이름: 채팅/탭 목록/접속 메시지에 적용 (이름표 패킷은 버전 모듈)
            Component name = auth.displayName(user);
            TextUtil.displayName(player, name);
            TextUtil.playerListName(player, name);
            if (event.joinMessage() != null) event.joinMessage(name.append(Component.text(" joined the game")));
        }
        if (darkforest.families() != null) darkforest.families().applyLeaderSkin(player, user);
    }
}
