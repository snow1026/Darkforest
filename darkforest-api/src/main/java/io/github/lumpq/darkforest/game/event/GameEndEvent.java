package io.github.lumpq.darkforest.game.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 승리 조건을 만족해 팀 게임의 승패가 정해진 뒤 발생합니다. 관리자가 중간에 끝낸 게임에서는 발생하지 않습니다. */
@SuppressWarnings("unused")
public final class GameEndEvent extends Event {
    /** 승패가 정해진 이유입니다. */
    public enum Reason {
        /** 한 가문만 남음 */
        LAST_FAMILY,
        /** 제한 시간이 지나 순위로 결정됨 */
        TIME_LIMIT
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final String winner;
    private final Reason reason;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param winner 승리한 가문. 무승부면 {@code null}
     * @param reason 승패가 정해진 이유
     */
    public GameEndEvent(String winner, Reason reason) {
        this.winner = winner;
        this.reason = reason;
    }

    /**
     * 승리한 가문을 반환합니다.
     *
     * @return 가문 이름. 무승부면 {@code null}
     */
    public String getWinner() { return winner; }

    /**
     * 승패가 정해진 이유를 반환합니다.
     *
     * @return 이유
     */
    public Reason getReason() { return reason; }

    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
