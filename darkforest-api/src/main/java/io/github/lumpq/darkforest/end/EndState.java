package io.github.lumpq.darkforest.end;

/** 엔드에 들어갈 수 있는지를 나타냅니다. */
public enum EndState {
    /** 들어갈 수 있음 */
    OPEN,
    /** 개방 시간이 아님 */
    SCHEDULE_CLOSED,
    /** 엔더드래곤이 처치되어 닫힘 */
    DRAGON_CLOSED
}
