package io.github.lumpq.darkforest.force.api;

/** 특정 아이템에서 지금 활성화된 효과 */
public record Active(ForceEffect effect, Binding binding, int level, double value) {
    /** parseSettings 가 반환한 객체 */
    public <T> T settings(Class<T> type) { return type.cast(binding.settings()); }
}
