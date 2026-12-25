package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Discord를 연동하지 않은 서버의 관리자에게 연동을 권합니다. 서버를 켤 때마다 한 사람에게 한 번만 보냅니다. */
public final class DiscordAdvice implements Listener {
    private final DarkforestImpl darkforest;
    private final Set<UUID> told = ConcurrentHashMap.newKeySet();

    public DiscordAdvice(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    /** 연동을 권할 상황인지 */
    public static boolean needed(DarkforestImpl darkforest) {
        return darkforest.plugin().getConfig().getBoolean("auth.discord.recommend", true) && !darkforest.auth().discordConfigured();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPermission(io.github.lumpq.darkforest.core.admin.Access.SETTINGS) || !needed(darkforest) || !told.add(player.getUniqueId())) return;
        Scheduler.runEntityLater(darkforest.plugin(), player, () -> TextUtil.send(player, """
                <#8fb4ff>[Darkforest] <white>Discord 연동을 적극 권장합니다.
                <gray>게임 안 채팅이 막혀 있어 가문의 대화, 침입·파괴 알림, 규칙과 패치 안내를 Discord로 합니다.
                <gray>방법: README의 <white>Discord 봇 준비</white>를 따라 <white>players.yml</white>의 <white>auth.discord</white>를 채우고 <white>/df reload auth
                <dark_gray>이 안내를 끄려면 auth.discord.recommend: false""".strip()), 60L);
    }
}
