package io.github.lumpq.darkforest.rune;

import java.util.List;

/**
 * 룬 설명의 기술 하나입니다. 수치는 그 등급의 값으로 채워져 있습니다.
 *
 * @param name 기술 이름
 * @param when 발동 조건
 * @param stats 능력치 줄
 */
public record RuneSkill(String name, String when, List<Stat> stats) {
    public RuneSkill {
        stats = List.copyOf(stats);
    }

    /**
     * 능력치 한 줄입니다.
     *
     * @param label 이름. 예) {@code 고정 피해}
     * @param value 값. 예) {@code 1초마다 0.5}
     */
    public record Stat(String label, String value) {}
}
