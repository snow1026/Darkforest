package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.core.common.math.Expr;
import io.github.lumpq.darkforest.cost.*;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 비용 증가 방식. "기본 비용(amount)" 에 "증가 기준 값(count)" 을 적용해 최종 비용을 계산합니다.
 * (예: 인챈트를 고정할 때마다 다음 고정 비용이 늘어남 → count = 이미 고정한 개수)
 * <p>
 *  NONE     : amount
 *  ADD      : amount + step * count                 (덧셈)
 *  MULTIPLY : amount * factor ^ count               (배수: 한 번마다 factor 배)
 *  POWER    : amount * (count + 1) ^ exponent       (제곱: exponent 2 면 1, 4, 9, 16 ...배)
 *  TABLE    : amount * table[count]                 (표: 범위를 넘으면 마지막 값)
 *  FORMULA  : 직접 쓴 식 (변수: amount, count, 그리고 호출하는 쪽이 넘긴 모든 변수)
 * <p>
 * 최종값은 round 로 정수화한 뒤 min / max 로 제한합니다. (min, max 가 0 이하이면 제한 없음)
 */
public record CostScaling(Mode mode, String variable, double step, double factor, double exponent, List<Double> table, String formula, Round round, double min, double max) {

    public enum Mode {
        NONE, ADD, MULTIPLY, POWER, TABLE, FORMULA;

        public static Mode of(String s) {
            if (s == null) return NONE;
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "add", "plus", "sum" -> ADD;
                case "multiply", "mul", "times", "geometric" -> MULTIPLY;
                case "power", "pow", "square" -> POWER;
                case "table", "list" -> TABLE;
                case "formula", "expression", "custom" -> FORMULA;
                default -> NONE;
            };
        }
    }

    public enum Round {
        NONE, FLOOR, CEIL, ROUND;

        public static Round of(String s) {
            if (s == null) return CEIL;
            return switch (s.trim().toLowerCase(Locale.ROOT)) {
                case "none", "off" -> NONE;
                case "floor", "down" -> FLOOR;
                case "round", "nearest" -> ROUND;
                default -> CEIL;
            };
        }
    }

    public static final CostScaling NONE = new CostScaling(Mode.NONE, "count", 0, 1, 1, List.of(1.0), "amount",
            Round.CEIL, 0, 0);

    /** 이 방식이 바꾸지 않는 비용인지 */
    public boolean isNone() { return mode == Mode.NONE && min <= 0 && max <= 0; }

    /**
     * 최종 비용 계산. 식이 잘못되어 계산할 수 없으면 NaN 을 반환합니다.
     * @param vars 식에서 쓸 수 있는 변수들 (이름은 소문자). variable 로 지정한 이름의 값이 count 가 됩니다.
     */
    public double apply(double amount, Map<String, Double> vars) {
        double count = vars.getOrDefault(variable.toLowerCase(Locale.ROOT), 0.0);
        double v = switch (mode) {
            case NONE -> amount;
            case ADD -> amount + step * count;
            case MULTIPLY -> amount * Math.pow(factor, count);
            case POWER -> amount * Math.pow(count + 1, exponent);
            case TABLE -> {
                if (table.isEmpty()) yield amount;
                int i = Math.clamp((int) Math.floor(count), 0, table.size() - 1);
                yield amount * table.get(i);
            }
            case FORMULA -> {
                Map<String, Double> all = new HashMap<>(vars);
                all.put("amount", amount);
                all.put("count", count);
                yield Expr.eval(formula, all);
            }
        };
        if (Double.isNaN(v) || Double.isInfinite(v)) return Double.NaN;
        v = switch (round) {
            case NONE -> v;
            case FLOOR -> Math.floor(v);
            case CEIL -> Math.ceil(v - 1e-9);
            case ROUND -> Math.round(v);
        };
        if (min > 0) v = Math.max(v, min);
        if (max > 0) v = Math.min(v, max);
        return Math.max(0, v);
    }
}
