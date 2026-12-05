package io.github.lumpq.darkforest.force.cost;

import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.api.ForceApi;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;
import java.util.logging.Logger;

/** force/costs.yml 을 읽은 결과 */
public final class CostConfig {

    public record CostSpec(CostEntry entry, String nameOverride, String unitOverride) {
        public String name() { return nameOverride != null ? nameOverride : entry.displayName(); }
        public String unit() { return unitOverride != null ? unitOverride : entry.unitText(); }
    }

    public record Lines(String header, String format, String free, String statusOk, String statusNo) {}

    private record Range(int min, int max, List<CostSpec> costs) {}

    private static final class Table {
        private final List<Range> ranges = new ArrayList<>();

        List<CostSpec> find(int target) {
            for (Range r : ranges) if (target >= r.min() && target <= r.max()) return r.costs();
            return null;
        }
    }

    public static final CostConfig EMPTY = new CostConfig(false, new Table(), Map.of(), Map.of(),
            new Lines("", "<name>", "", "", ""), CustomItems.EMPTY);

    private final boolean enabled;
    private final Table defaults;
    private final Map<String, Table> groups;
    private final Map<String, Double> refund;
    private final Lines lines;
    private final CustomItems items;

    private CostConfig(boolean enabled, Table defaults, Map<String, Table> groups, Map<String, Double> refund,
                       Lines lines, CustomItems items) {
        this.enabled = enabled;
        this.defaults = defaults;
        this.groups = groups;
        this.refund = refund;
        this.lines = lines;
        this.items = items;
    }

    public boolean enabled() { return enabled; }
    public Lines lines() { return lines; }
    public CustomItems items() { return items; }

    /** 결과(success/fail/down/destroy)별 환급 비율(%) */
    public double refundPercent(String resultKey) { return refund.getOrDefault(resultKey, 0.0); }

    /** 목표 단계로 강화할 때 필요한 비용 (그룹 설정 -> default -> 없음) */
    public List<CostSpec> costsFor(ForceConfig.Rule rule, int target) {
        if (!enabled) return List.of();
        Table g = groups.get(rule.name());
        List<CostSpec> r = g != null ? g.find(target) : null;
        if (r == null) r = defaults.find(target);
        return r == null ? List.of() : r;
    }

    // ------------------------------------------------------------ load
    public static CostConfig load(Logger log, ConfigurationSection yaml, boolean warn) {
        boolean enabled = yaml.getBoolean("enabled", true);
        CustomItems items = CustomItems.load(log, yaml.getConfigurationSection("items"));

        Map<String, Double> refund = new HashMap<>();
        ConfigurationSection rs = sec(yaml, "refund");
        for (String k : List.of("success", "fail", "down", "destroy")) refund.put(k, rs.getDouble(k, 0));

        ConfigurationSection ls = sec(yaml, "lines");
        Lines lines = new Lines(ls.getString("header", ""),
                ls.getString("format", "<gray>- <name> <white><amount><unit> <status>"),
                ls.getString("free", ""), ls.getString("status-ok", "<green>✔"), ls.getString("status-no", "<red>✘"));

        ConfigurationSection costs = sec(yaml, "costs");
        Table def = table(costs.getConfigurationSection("default"), log, items, warn, "default");
        Map<String, Table> groups = new HashMap<>();
        ConfigurationSection gs = costs.getConfigurationSection("groups");
        if (gs != null) {
            for (String key : gs.getKeys(false)) {
                Table t = table(gs.getConfigurationSection(key), log, items, warn, key);
                for (String g : key.split(",")) groups.put(g.trim(), t);
            }
        }
        return new CostConfig(enabled, def, groups, refund, lines, items);
    }

    private static Table table(ConfigurationSection s, Logger log, CustomItems items, boolean warn, String where) {
        Table t = new Table();
        if (s == null) return t;
        for (String key : s.getKeys(false)) {
            int[] r = range(key);
            if (r == null) {
                log.warning("[costs.yml " + where + "] 단계 키를 읽을 수 없습니다: " + key);
                continue;
            }
            t.ranges.add(new Range(r[0], r[1], entries(s, key, log, items, warn, where)));
        }
        return t;
    }

    private static List<CostSpec> entries(ConfigurationSection s, String key, Logger log, CustomItems items,
                                          boolean warn, String where) {
        List<ConfigurationSection> raw = new ArrayList<>();
        if (s.isList(key)) {
            for (Map<?, ?> m : s.getMapList(key)) raw.add(toSection(m));
        } else if (s.isConfigurationSection(key)) {
            raw.add(s.getConfigurationSection(key));
        }

        List<CostSpec> out = new ArrayList<>();
        for (ConfigurationSection e : raw) {
            String type = e.getString("type", "item");
            ForceCostType t = ForceApi.costType(type);
            if (t == null || !ForceApi.costEnabled(t)) {
                // 비용이 조용히 공짜가 되면 안 되므로, 알 수 없거나 꺼진 종류는 "지불 불가"로 처리
                if (warn) log.warning("[costs.yml " + where + " " + key + "] 사용할 수 없는 비용 종류: " + type);
                out.add(new CostSpec(new Unavailable(type), e.getString("name"), e.getString("unit")));
                continue;
            }
            try {
                out.add(new CostSpec(t.parse(e, items), e.getString("name"), e.getString("unit")));
            } catch (RuntimeException ex) {
                log.warning("[costs.yml " + where + " " + key + "] '" + type + "' 설정 오류: " + ex.getMessage());
                out.add(new CostSpec(new Unavailable(type), e.getString("name"), e.getString("unit")));
            }
        }
        return out;
    }

    private static ConfigurationSection toSection(Map<?, ?> m) {
        Map<String, Object> copy = new LinkedHashMap<>();
        m.forEach((k, v) -> copy.put(String.valueOf(k), v));
        return new MemoryConfiguration().createSection("e", copy);
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }

    private static int[] range(String key) {
        try {
            if (key.contains("-")) {
                String[] sp = key.split("-");
                return new int[]{Integer.parseInt(sp[0].trim()), Integer.parseInt(sp[1].trim())};
            }
            int v = Integer.parseInt(key.trim());
            return new int[]{v, v};
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 알 수 없거나 비활성화된 비용 종류: 항상 지불 불가 */
    private record Unavailable(String type) implements CostEntry {
        @Override public String displayName() { return "<red>사용 불가 비용(" + type + ")"; }
        @Override public String amountText() { return "-"; }
        @Override public boolean has(CostContext ctx) { return false; }
        @Override public String haveText(CostContext ctx) { return "-"; }
        @Override public boolean take(CostContext ctx) { return false; }
    }
}
