package io.github.lumpq.darkforest.enhance;

/**
 * 강화 한 번의 확률입니다. 모든 값은 퍼센트(0~100)입니다.
 *
 * @param success 성공 확률
 * @param down 단계가 내려갈 확률
 * @param destroy 파괴될 확률
 * @param downOnFail 실패했을 때 단계가 내려갈 조건부 확률. 안내 문구에 사용
 * @param destroyOnFail 실패했을 때 파괴될 조건부 확률. 안내 문구에 사용
 */
public record EnhanceChance(double success, double down, double destroy, double downOnFail, double destroyOnFail) {
    /** @return 단계가 그대로 유지될 확률 */
    public double fail() { return Math.max(0, 100 - success - down - destroy); }
}
