package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.*;

import java.util.ArrayList;
import java.util.List;

/** "목표 단계 범위 → 비용 목록" 표 (costs.yml 의 default / groups 항목 하나) */
public final class CostTable {
    private record Range(int min, int max, List<CostSpec> costs) {}

    private final List<Range> ranges = new ArrayList<>();

    public void add(int min, int max, List<CostSpec> costs) { ranges.add(new Range(min, max, costs)); }

    /** 해당 단계의 비용. 정의가 없으면 null (빈 목록은 "명시적으로 무료") */
    public List<CostSpec> find(int target) {
        for (Range r : ranges) if (target >= r.min() && target <= r.max()) return r.costs();
        return null;
    }
}
