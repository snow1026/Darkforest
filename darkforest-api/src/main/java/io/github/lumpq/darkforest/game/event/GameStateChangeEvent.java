package io.github.lumpq.darkforest.game.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 팀 게임이 시작되거나 끝난 뒤 발생합니다. 시작할 때는 가문 위치가 이미 정해져 있습니다. */
@SuppressWarnings("unused")
public final class GameStateChangeEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final boolean running;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param running 시작했으면 {@code true}
     */
    public GameStateChangeEvent(boolean running) {
        this.running = running;
    }

    /**
     * 바뀐 뒤의 상태를 반환합니다.
     *
     * @return 시작했으면 {@code true}, 끝났으면 {@code false}
     */
    public boolean isRunning() { return running; }

    @Override public HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
