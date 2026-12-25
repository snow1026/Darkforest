package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.core.common.math.Expr;
import io.github.lumpq.darkforest.cost.CostRegistry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;
import java.util.logging.Logger;

/**
 * "상황에 따라 변하는 비용". 비용 항목의 amount 가 숫자 또는 수식이고, scaling 으로 증가 규칙을 줄 수 있습니다.
 * 항목 종류(type)는 items.yml 과 같은 CostType 을 그대로 사용하므로
 * item / exp-level / exp-points / food / health / money / 외부 플러그인 비용을 모두 쓸 수 있습니다.
 *
 * <pre>
 * costs:
 *   - { type: item, material: LAPIS_LAZULI, amount: 1 }
 *   - { type: exp-level, amount: "2 + enchants" }      # amount 에 수식 가능
 *   - { type: money, amount: 500, scale: false }        # scale: false = 증가 규칙을 적용하지 않음
 * scaling: { mode: multiply, variable: locks, factor: 2 }
 * </pre>
 */
public final class ScaledCost {
    /** amount / scaling.formula 에서 쓸 수 있는 변수 이름들 */
    public static final Set<String> VARIABLES = Set.of("amount", "count", "locks", "rolls", "enchants", "capacity", "max", "level", "cursed");

    public static final ScaledCost EMPTY = new ScaledCost(List.of(), CostScaling.NONE);

    private final List<Map<String, Object>> raw;
    private final CostScaling scaling;
    private final Set<String> warnedScaling = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private ScaledCost(List<Map<String, Object>> raw, CostScaling scaling) {
        this.raw = raw;
        this.scaling = scaling;
    }

    @SuppressWarnings("unused")
    public CostScaling scaling() { return scaling; }

    public boolean isEmpty() { return raw.isEmpty(); }

    // ------------------------------------------------------------ 읽기
    /** section: costs(목록) 와 scaling(섹션)을 가진 섹션. null 이면 비용 없음 */
    public static ScaledCost parse(ConfigurationSection section, Logger log, String where) {
        if (section == null) return EMPTY;
        List<Map<String, Object>> raw = new ArrayList<>();
        for (Map<?, ?> m : section.getMapList("costs")) {
            Map<String, Object> copy = new LinkedHashMap<>();
            m.forEach((k, v) -> copy.put(String.valueOf(k), v));
            Object amount = copy.get("amount");
            if (amount instanceof String s) {
                String err = Expr.validate(s, VARIABLES);
                if (err != null) log.warning("[" + where + "] amount 수식 오류 (" + s + "): " + err);
            }
            raw.add(copy);
        }
        return new ScaledCost(List.copyOf(raw), parseScaling(section.getConfigurationSection("scaling"), log, where));
    }

    public static CostScaling parseScaling(ConfigurationSection s, Logger log, String where) {
        if (s == null) return CostScaling.NONE;
        CostScaling.Mode mode = CostScaling.Mode.of(s.getString("mode", "none"));
        List<Double> table = new ArrayList<>();
        for (Object o : s.getList("table", List.of())) {
            if (o instanceof Number n) table.add(n.doubleValue());
        }
        if (table.isEmpty()) table.add(1.0);
        String formula = s.getString("formula", "amount");
        if (mode == CostScaling.Mode.FORMULA) {
            String err = Expr.validate(formula, VARIABLES);
            if (err != null) log.warning("[" + where + ".scaling] formula 오류 (" + formula + "): " + err);
        }
        String variable = s.getString("variable", "count").trim().toLowerCase(Locale.ROOT);
        if (!VARIABLES.contains(variable) || variable.equals("amount")) {
            log.warning("[" + where + ".scaling] variable 이 올바르지 않습니다: " + variable + " (count 사용)");
            variable = "count";
        }
        return new CostScaling(mode, variable, s.getDouble("step", 1), s.getDouble("factor", 2),
                s.getDouble("exponent", 2), List.copyOf(table), formula,
                CostScaling.Round.of(s.getString("round", "ceil")), s.getDouble("min", 0), s.getDouble("max", 0));
    }

    // ------------------------------------------------------------ 계산
    /**
     * 현재 상황(vars)에서 지불해야 하는 비용 목록. 0 이하가 되는 항목은 생략합니다.
     * @param vars 변수 값 (이름은 소문자)
     */
    public List<CostSpec> resolve(Map<String, Double> vars, CustomItems items, Logger log, String where, CostRegistry registry) {
        List<CostSpec> out = new ArrayList<>();
        Map<String, Double> v = new HashMap<>(vars);
        v.putIfAbsent("count", 0.0);

        for (Map<String, Object> entry : raw) {
            String type = String.valueOf(entry.getOrDefault("type", "item"));
            String name = entry.get("name") == null ? null : String.valueOf(entry.get("name"));
            String unit = entry.get("unit") == null ? null : String.valueOf(entry.get("unit"));

            double base = baseAmount(entry.get("amount"), v);
            if (Double.isNaN(base)) {
                out.add(new CostSpec(CostParser.unavailable(type), name, unit));
                continue;
            }
            boolean scale = !"false".equalsIgnoreCase(String.valueOf(entry.getOrDefault("scale", true)));
            double finalAmount = base;
            if (scale && !scaling.isNone()) {
                finalAmount = scaling.apply(base, v);
                if (Double.isNaN(finalAmount)) {
                    if (warnedScaling.add(where)) {
                        log.warning("[" + where + "] 비용 증가식을 계산할 수 없습니다. 해당 비용을 사용할 수 없도록 처리합니다.");
                    }
                    out.add(new CostSpec(CostParser.unavailable(type), name, unit));
                    continue;
                }
            }
            if (finalAmount <= 0) continue;   // 0 이하 = 무료

            Map<String, Object> copy = new LinkedHashMap<>(entry);
            copy.put("amount", finalAmount == Math.rint(finalAmount) && finalAmount < Integer.MAX_VALUE
                    ? (Object) (int) finalAmount : (Object) finalAmount);
            ConfigurationSection sec = new MemoryConfiguration().createSection("e", copy);
            out.add(CostParser.spec(sec, log, items, false, where, registry));
        }
        return out;
    }

    private static double baseAmount(Object amount, Map<String, Double> vars) {
        if (amount == null) return 1;
        if (amount instanceof Number n) return n.doubleValue();
        String s = String.valueOf(amount).trim();
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException ignored) { }
        return Expr.eval(s, vars);
    }
}
