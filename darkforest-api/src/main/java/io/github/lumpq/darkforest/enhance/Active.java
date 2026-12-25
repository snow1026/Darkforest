package io.github.lumpq.darkforest.enhance;

/** An effect that is active for a specific item and enhancement level. */
public record Active(EnhanceEffect effect, Binding binding, int level, double value) {
    public <T> T settings(Class<T> type) { return type.cast(binding.settings()); }
}
