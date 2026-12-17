package io.github.lumpq.darkforest.force.api;

/** An effect that is active for a specific item and enhancement level. */
public record Active(ForceEffect effect, Binding binding, int level, double value) {
    public <T> T settings(Class<T> type) { return type.cast(binding.settings()); }
}
