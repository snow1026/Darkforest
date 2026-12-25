package io.github.lumpq.darkforest.end;

import java.time.Instant;
import java.util.Optional;

/** {@code world.yml}의 엔드 개방 일정과 드래곤 처치 후 폐쇄를 조회하고 제어하는 서비스입니다. */
@SuppressWarnings("unused")
public interface EndApi {
    /**
     * 현재 상태를 반환합니다.
     *
     * @return 엔드 상태
     */
    EndState state();

    /**
     * 지금 엔드에 들어갈 수 있는지 확인합니다.
     *
     * @return {@link EndState#OPEN}이면 {@code true}
     */
    default boolean isOpen() { return state() == EndState.OPEN; }

    /**
     * 다음 정기 개방 시각을 반환합니다.
     *
     * @return 다음 개방 시각. 예정된 일정이 없으면 빈 값
     */
    Optional<Instant> nextOpening();

    /** 일정과 드래곤 폐쇄를 무시하고 다음 정기 개방 시각까지 엔드를 엽니다. */
    void open();

    /** 드래곤 처치로 인한 폐쇄와 폐쇄 예약을 해제합니다. 정기 일정은 그대로 적용됩니다. */
    void clearDragonClose();
}
