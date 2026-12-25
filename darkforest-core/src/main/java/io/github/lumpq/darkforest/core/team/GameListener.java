package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.avatar.event.AvatarDeathEvent;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.Locale;

/** 팀 게임의 접속, 사망, 부활 위치, 채팅 규칙 */
public final class GameListener implements Listener {
    private final DarkforestImpl darkforest;
    private final GameService game;
    private final FamilyService families;

    public GameListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.game = darkforest.gameService();
        this.families = darkforest.familyService();
    }

    // ------------------------------------------------------------ 접속
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || game.remaining(event.getUniqueId()) <= 0) return;
        darkforest.platform().disallow(event, AsyncPlayerPreLoginEvent.Result.KICK_BANNED, game.kickMessage(event.getUniqueId()));
    }

    /** 아바타가 저장한 상태를 모두 복구한 뒤에 이동 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Scheduler.runEntityLater(darkforest.plugin(), player, () -> game.joined(player), 10L);
    }

    // ------------------------------------------------------------ 사망과 부활
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) { game.died(event.getEntity().getUniqueId(), false); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onAvatarDeath(AvatarDeathEvent event) { game.died(event.getAvatar().owner(), true); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Location spawn = game.spawn(families.familyOf(event.getPlayer().getUniqueId()));
        if (spawn != null) event.setRespawnLocation(spawn);
        // 죽어 있는 동안 게임이 시작되어 받지 못한 파일런 등을 처리
        Scheduler.runPlayerLater(darkforest.plugin(), event.getPlayer(), () -> game.joined(event.getPlayer()), 5L);
    }

    // ------------------------------------------------------------ 채팅
    private boolean restricted(Player player) {
        return !player.hasPermission("darkforest.chat.bypass")
                && (game.running() || !game.config().getBoolean("game.chat.only-during-game", false));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        String mode = game.config().getString("game.chat.mode", "blocked").toLowerCase(Locale.ROOT);
        if (mode.equals("all") || !restricted(event.getPlayer())) return;
        event.setCancelled(true);
        FamilyData family = mode.equals("family") ? families.familyOf(event.getPlayer().getUniqueId()) : null;
        if (family == null) {
            game.notice().send(event.getPlayer(), "chat-blocked");
            return;
        }
        game.notice().send(families.online(family), "family-chat", Var.text("family", family.familyName()),
                Var.text("player", event.getPlayer().getName()), Var.mini("message", Mini.escape(event.getMessage())));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (game.config().getString("game.chat.mode", "blocked").equalsIgnoreCase("all") || !restricted(event.getPlayer())) return;
        String label = event.getMessage().substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        label = label.substring(label.indexOf(':') + 1);
        if (!game.config().getStringList("game.chat.blocked-commands").contains(label)) return;
        event.setCancelled(true);
        game.notice().send(event.getPlayer(), "chat-blocked");
    }
}
