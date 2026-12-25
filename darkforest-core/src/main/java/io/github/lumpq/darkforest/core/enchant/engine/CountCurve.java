package io.github.lumpq.darkforest.core.enchant.engine;

import io.github.lumpq.darkforest.core.common.math.Expr;

import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;

/**
 * "인챈트 슬롯이 1칸 늘어날 확률" 함수: x(현재 슬롯 수) → y(확률 %).
 * <p>
 *  FORMULA  : y = 수식(x, max, rolls, locks, enchants ...)
 *  TABLE    : 표에 적은 값. x 가 표에 없으면 "더 작은 x 중 가장 가까운 값", 그것도 없으면 defaultValue
 *  CONSTANT : 항상 같은 값
 * 결과는 [min, max] 와 [0, 100] 으로 제한됩니다.
 */
public final class CountCurve {
    public enum Mode { FORMULA, TABLE, CONSTANT }

    private final Mode mode;
    private final String formula;
    private final NavigableMap<Integer, Double> table;
    private final double constant;
    private final double defaultValue;
    private final double min;
    private final double max;

    public CountCurve(Mode mode, String formula, NavigableMap<Integer, Double> table, double constant, double defaultValue, double min, double max) {
        this.mode = mode;
        this.formula = formula;
        this.table = table;
        this.constant = constant;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
    }

    public Mode mode() { return mode; }

    @SuppressWarnings("unused")
    public String formula() { return formula; }

    /**
     * 확률(%). 계산할 수 없으면(수식 오류) 0.
     * @param x    현재 슬롯 수
     * @param vars 수식에서 쓸 추가 변수 (이름은 소문자). x 는 자동으로 추가됩니다.
     */
    public double chance(int x, Map<String, Double> vars) {
        double y = switch (mode) {
            case CONSTANT -> constant;
            case TABLE -> {
                Map.Entry<Integer, Double> e = table.floorEntry(x);
                yield e != null ? e.getValue() : defaultValue;
            }
            case FORMULA -> {
                Map<String, Double> all = new HashMap<>(vars);
                all.put("x", (double) x);
                all.putIfAbsent("capacity", (double) x);
                double v = Expr.eval(formula, all);
                yield Double.isNaN(v) || Double.isInfinite(v) ? 0 : v;
            }
        };
        y = Math.max(y, min);
        y = Math.min(y, max);
        return Math.clamp(y, 0.0, 100.0);
    }
}
