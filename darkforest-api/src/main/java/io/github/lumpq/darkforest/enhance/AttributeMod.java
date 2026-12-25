package io.github.lumpq.darkforest.enhance;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;

/**
 * 바닐라 속성 툴팁 모양으로 표시할 항목입니다.
 *
 * @param attribute 속성
 * @param operation 계산 방식
 * @param amount 수치. 비율이면 1.0이 100%
 */
public record AttributeMod(Attribute attribute, AttributeModifier.Operation operation, double amount) {}
