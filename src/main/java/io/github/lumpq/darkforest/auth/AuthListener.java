package io.github.lumpq.darkforest.auth;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.Darkforest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.regex.Pattern;

/** 미등록 플레이어 차단, 등록자의 게임 내 이름 변경 */
public final class AuthListener implements Listener {
    /** 마인크래프트의 실제 프로필 이름으로 쓸 수 있는 형태 */
    private static final Pattern PROFILE_NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");

    private final AuthService auth;

    public AuthListener(AuthService auth) {
        this.auth = auth;
        registerNameTag();
    }

    /** 머리 위 이름표(한글 포함). ProtocolLib 이 없으면 채팅·탭 목록만 바뀝니다. */
    private void registerNameTag() {
        Darkforest plugin = Darkforest.darkforest;
        if (!plugin.getConfig().getBoolean("auth.rename.nametag", true)) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("ProtocolLib")) {
            plugin.getLogger().warning("ProtocolLib 이 없어 한글 이름표를 표시할 수 없습니다.");
            return;
        }
        try {
            NameTagPackets.register(plugin, auth);
        } catch (Exception | LinkageError e) {
            plugin.getLogger().warning("이름표 기능을 켜지 못했습니다 (ProtocolLib 버전 확인): " + e.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        AuthSettings s = auth.settings();
        if (!s.enabled()) return;

        if (!auth.isDenied(event.getUniqueId())) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, auth.kickMessage(event.getName()));
            return;
        }

        AuthUser user = auth.store().byUuid(event.getUniqueId());
        if (user == null) return;

        // 마인크래프트 닉네임을 바꾼 경우 저장 정보 갱신
        if (!user.minecraftName().equalsIgnoreCase(event.getName())
                && !event.getName().equalsIgnoreCase(user.userName())) {
            try {
                auth.store().save(user.withMinecraftName(event.getName()));
            } catch (Exception e) {
                Darkforest.darkforest.getLogger().warning("[Darkforest] 마인크래프트 닉네임 갱신 실패: " + e.getMessage());
            }
        }

        // 영문/숫자/_ 이름은 프로필 이름 자체를 변경 (머리 위 이름표까지 바뀜)
        if (s.renameMinecraft() && PROFILE_NAME.matcher(user.userName()).matches()) {
            PlayerProfile original = event.getPlayerProfile();
            PlayerProfile renamed = Bukkit.createProfileExact(event.getUniqueId(), user.userName());
            renamed.setProperties(original.getProperties());   // 스킨 유지
            event.setPlayerProfile(renamed);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        AuthSettings s = auth.settings();
        if (!s.enabled() || !s.renameMinecraft()) return;
        Player player = event.getPlayer();
        AuthUser user = auth.store().byUuid(player.getUniqueId());
        if (user == null) return;

        // 한글 등 프로필에 쓸 수 없는 이름: 채팅/탭 목록/접속 메시지에 적용 (이름표는 NameTagPackets)
        Component name = Component.text(user.userName());
        player.displayName(name);
        player.playerListName(name);
        if (event.joinMessage() != null) {
            event.joinMessage(Component.translatable("multiplayer.player.joined", NamedTextColor.YELLOW, name));
        }
    }
}
