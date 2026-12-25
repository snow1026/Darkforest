package io.github.lumpq.darkforest.pylon.event;

import io.github.lumpq.darkforest.pylon.Pylon;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 구성원이 파일런 메뉴의 첫 화면을 열기 직전에 발생합니다. 취소하면 열리지 않습니다. */
@SuppressWarnings("unused")
public final class PylonMenuOpenEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Pylon pylon;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 플레이어
     * @param pylon 메뉴를 여는 파일런
     */
    public PylonMenuOpenEvent(Player player, Pylon pylon) {
        super(player);
        this.pylon = pylon;
    }

    /**
     * 메뉴를 여는 파일런을 반환합니다.
     *
     * @return 파일런
     */
    public Pylon getPylon() { return pylon; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
