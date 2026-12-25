package io.github.lumpq.darkforest.core.team;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSpawnChangeEvent;

/**
 * 게임 중 침대로 부활 위치를 바꾸지 못하게 합니다. Paper가 이 이벤트를 없앨 예정이라 다른 규칙과 분리했습니다.
 * 이벤트가 없는 서버에서도 부활할 때 가문 위치로 보내므로 안내 메시지만 빠집니다.
 */
@SuppressWarnings("removal")
public final class BedListener implements Listener {
    private final GameService game;

    public BedListener(GameService game) {
        this.game = game;
    }

    public static boolean supported() {
        try {
            Class.forName("org.bukkit.event.player.PlayerSpawnChangeEvent");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawnChange(PlayerSpawnChangeEvent event) {
        if (event.getCause() != PlayerSpawnChangeEvent.Cause.BED && event.getCause() != PlayerSpawnChangeEvent.Cause.RESPAWN_ANCHOR) return;
        if (!game.running() || !game.config().getBoolean("game.respawn.block-bed", true)) return;
        event.setCancelled(true);
        game.notice().send(event.getPlayer(), "bed-blocked");
    }
}
