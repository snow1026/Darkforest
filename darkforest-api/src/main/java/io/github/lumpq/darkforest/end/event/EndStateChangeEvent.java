package io.github.lumpq.darkforest.end.event;

import io.github.lumpq.darkforest.end.EndState;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 엔드가 열리거나 닫혔을 때 발생합니다. 1초마다 확인하므로 실제 변경보다 조금 늦을 수 있습니다. */
@SuppressWarnings("unused")
public final class EndStateChangeEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final EndState from;
    private final EndState to;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param from 이전 상태
     * @param to 새 상태
     */
    public EndStateChangeEvent(EndState from, EndState to) {
        this.from = from;
        this.to = to;
    }

    /** @return 이전 상태 */
    public EndState getFrom() { return from; }
    /** @return 새 상태 */
    public EndState getTo() { return to; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
