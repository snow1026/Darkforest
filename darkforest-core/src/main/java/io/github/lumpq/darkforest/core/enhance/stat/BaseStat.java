package io.github.lumpq.darkforest.core.enhance.stat;

import io.github.lumpq.darkforest.core.enhance.BaseEffect;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import org.bukkit.plugin.Plugin;

/** 내장 능력치의 공통 부모입니다. */
abstract class BaseStat extends BaseEffect implements EnhanceStat {
    protected BaseStat(Plugin owner, String id) { super(owner, id); }
}
