package io.github.lumpq.darkforest.game.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 팀 게임이 멈추거나 다시 이어진 뒤 발생합니다. */
@SuppressWarnings("unused")
public final class GamePauseEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final boolean paused;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param paused 멈췄으면 {@code true}
     */
    public GamePauseEvent(boolean paused) {
        this.paused = paused;
    }

    /** @return 멈췄으면 {@code true}, 다시 이어졌으면 {@code false} */
    public boolean isPaused() { return paused; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
