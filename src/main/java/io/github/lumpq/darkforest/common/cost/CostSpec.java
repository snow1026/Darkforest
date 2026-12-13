package io.github.lumpq.darkforest.common.cost;

/** 비용 한 줄: 비용 항목 + 표시 이름/단위 덮어쓰기 (costs.yml / enchant.yml 의 name, unit) */
public record CostSpec(CostEntry entry, String nameOverride, String unitOverride) {
    public String name() { return nameOverride != null ? nameOverride : entry.displayName(); }
    public String unit() { return unitOverride != null ? unitOverride : entry.unitText(); }
}
