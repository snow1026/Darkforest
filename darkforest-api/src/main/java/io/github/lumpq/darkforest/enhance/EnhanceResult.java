package io.github.lumpq.darkforest.enhance;

/** 강화 시도의 결과입니다. */
public enum EnhanceResult {
    /** 단계가 올라감 */
    SUCCESS,
    /** 단계 유지 */
    FAIL,
    /** 단계가 내려감 */
    DOWN,
    /** 아이템이 파괴됨 */
    DESTROY
}
