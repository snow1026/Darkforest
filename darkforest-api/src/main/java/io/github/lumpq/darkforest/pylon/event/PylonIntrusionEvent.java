package io.github.lumpq.darkforest.pylon.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 다른 가문의 플레이어가 활성화된 보호 구역에 들어온 순간 발생합니다. 취소하면 알림과 기록을 남기지 않지만 구역의 효과는 그대로 적용됩니다. */
@SuppressWarnings("unused")
public final class PylonIntrusionEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final String family;
    private final String intruderFamily;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 플레이어
     * @param family 보호 구역의 가문
     * @param intruderFamily 들어온 플레이어의 가문. 없으면 {@code null}
     */
    public PylonIntrusionEvent(Player player, String family, String intruderFamily) {
        super(player);
        this.family = family;
        this.intruderFamily = intruderFamily;
    }

    /**
     * 보호 구역을 가진 가문을 반환합니다.
     *
     * @return 가문 이름
     */
    public String getFamily() { return family; }

    /**
     * 들어온 플레이어의 가문을 반환합니다.
     *
     * @return 가문 이름. 없으면 {@code null}
     */
    public String getIntruderFamily() { return intruderFamily; }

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
