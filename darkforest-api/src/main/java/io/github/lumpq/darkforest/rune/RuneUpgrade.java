package io.github.lumpq.darkforest.rune;

import io.github.lumpq.darkforest.cost.CostEntry;

import java.util.List;

/**
 * 룬을 다음 등급으로 올릴 때의 조건입니다.
 *
 * @param next 성공했을 때의 룬
 * @param chance 성공 확률(%)
 * @param costs 비용. 무료면 빈 목록
 */
public record RuneUpgrade(Rune next, double chance, List<CostEntry> costs) {
    public RuneUpgrade {
        costs = List.copyOf(costs);
    }
}
