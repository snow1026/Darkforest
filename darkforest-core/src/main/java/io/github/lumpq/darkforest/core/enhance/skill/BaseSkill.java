package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.core.enhance.BaseEffect;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import org.bukkit.plugin.Plugin;

/** 내장 특수 능력의 공통 부모입니다. */
abstract class BaseSkill extends BaseEffect implements EnhanceSkill {
    protected BaseSkill(Plugin owner, String id) { super(owner, id); }
}
