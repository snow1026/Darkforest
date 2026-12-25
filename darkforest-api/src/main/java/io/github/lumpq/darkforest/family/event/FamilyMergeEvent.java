package io.github.lumpq.darkforest.family.event;

import io.github.lumpq.darkforest.family.Family;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 두 가문이 하나로 합쳐진 뒤 발생합니다. 명령어와 파일런 파괴로 인한 합병에 모두 발생합니다. */
@SuppressWarnings("unused")
public final class FamilyMergeEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Family family;
    private final Family absorbed;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param family 합쳐진 뒤의 가문
     * @param absorbed 사라진 가문의 마지막 상태
     */
    public FamilyMergeEvent(Family family, Family absorbed) {
        this.family = family;
        this.absorbed = absorbed;
    }

    /**
     * 남은 가문을 반환합니다. 사라진 가문의 구성원이 포함되어 있습니다.
     *
     * @return 합쳐진 뒤의 가문
     */
    public Family getFamily() { return family; }

    /**
     * 사라진 가문을 반환합니다.
     *
     * @return 합치기 직전의 가문
     */
    public Family getAbsorbed() { return absorbed; }

    @Override public HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
