package io.github.lumpq.darkforest.family.event;

import io.github.lumpq.darkforest.family.FamilyVote;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 가문 투표가 끝난 뒤 발생합니다. 결정된 일을 실행한 뒤이며, 메인 스레드(Folia에서는 전역 region)에서 호출됩니다. */
@SuppressWarnings("unused")
public final class FamilyVoteEndEvent extends Event {
    /** 투표가 끝난 결과입니다. */
    public enum Result {
        /** 가결되어 실행함 */
        PASSED,
        /** 부결됨 */
        FAILED,
        /** 가결되었지만 실행하지 못함 */
        NOT_APPLIED,
        /** 취소됨 */
        CANCELLED
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final FamilyVote vote;
    private final Result result;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param vote 끝난 투표
     * @param result 결과
     */
    public FamilyVoteEndEvent(FamilyVote vote, Result result) {
        this.vote = vote;
        this.result = result;
    }

    /** @return 끝난 투표 */
    public FamilyVote getVote() { return vote; }
    /** @return 결과 */
    public Result getResult() { return result; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
