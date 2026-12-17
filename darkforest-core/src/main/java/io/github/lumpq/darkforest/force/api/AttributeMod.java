package io.github.lumpq.darkforest.force.api;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;

/**
 * 능력치가 "attribute 처럼" 제공하는 수치 기여분. lore.stats.mode: minecraft 일 때 바닐라 속성 툴팁처럼 표시하는 데 사용됩니다.
 *  amount : ADD_NUMBER 는 수치 그대로, ADD_SCALAR / MULTIPLY_SCALAR_1 은 비율(1.0 = 100%)
 */
public record AttributeMod(Attribute attribute, AttributeModifier.Operation operation, double amount) {}
