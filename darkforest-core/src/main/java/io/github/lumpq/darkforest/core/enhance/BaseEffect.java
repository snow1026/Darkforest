package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

/** 내장 효과의 소유자와 ID를 보관하는 공통 부모입니다. */
public abstract class BaseEffect implements EnhanceEffect {
    private final Plugin owner;
    private final String id;

    protected BaseEffect(Plugin owner, String id) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.id = Objects.requireNonNull(id, "id");
    }

    @Override public final Plugin owner() { return owner; }
    @Override public final String id() { return id; }
}
