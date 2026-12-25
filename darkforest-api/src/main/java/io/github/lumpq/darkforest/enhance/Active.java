package io.github.lumpq.darkforest.enhance;

/**
 * 특정 아이템과 강화 단계에서 적용 중인 효과입니다.
 *
 * @param effect 적용 중인 효과
 * @param binding 아이템 그룹의 설정
 * @param level 강화 단계
 * @param value 이 단계의 누적 수치
 */
public record Active(EnhanceEffect effect, Binding binding, int level, double value) {
    /**
     * {@link EnhanceEffect#parseSettings}가 만든 설정 객체를 꺼냅니다.
     *
     * @param type 설정 타입
     * @param <T> 설정 타입
     * @return 설정 객체. 없으면 {@code null}
     * @throws ClassCastException 타입이 다른 경우
     */
    public <T> T settings(Class<T> type) { return type.cast(binding.settings()); }
}
