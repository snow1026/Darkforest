package io.github.lumpq.darkforest.enhance;

/** 강화 단계를 누적 효과 수치로 바꾸는 함수입니다. */
@FunctionalInterface
public interface Curve {
    /**
     * 강화 단계의 누적 수치를 계산합니다.
     *
     * @param level 강화 단계
     * @param itemMax 아이템의 최대 강화 단계
     * @return 누적 수치. 효과가 시작되기 전 단계면 0
     */
    double at(int level, int itemMax);
}
