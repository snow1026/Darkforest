package io.github.lumpq.darkforest.family.event;

import io.github.lumpq.darkforest.family.Family;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 가문이 만들어지거나 바뀌거나 삭제된 뒤에 발생합니다. 메인 스레드(Folia에서는 전역 region)에서 호출됩니다. */
@SuppressWarnings("unused")
public final class FamilyChangeEvent extends Event {
    /** 변경 종류입니다. */
    public enum Type {
        /** 새 가문이 만들어짐 */
        CREATED,
        /** 구성원 또는 설정이 바뀜 */
        UPDATED,
        /** 가문이 삭제됨 */
        REMOVED
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final Family family;
    private final Type type;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param family 변경된 가문
     * @param type 변경 종류
     */
    public FamilyChangeEvent(Family family, Type type) {
        this.family = family;
        this.type = type;
    }

    /** @return 변경 후의 가문. 삭제됐다면 삭제 직전의 정보 */
    public Family getFamily() { return family; }
    /** @return 변경 종류 */
    public Type getType() { return type; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
