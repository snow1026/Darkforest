package io.github.lumpq.darkforest.force.cost;

import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.api.ForceApi;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;
import java.util.logging.Logger;

/** force/costs.yml 을 읽은 결과: 단계별 비용, 환급 비율, 커스텀 아이템, 보호 아이템 */
public final class CostConfig {

    public record CostSpec(CostEntry entry, String nameOverride, String unitOverride) {
        public String name() { return nameOverride != null ? nameOverride : entry.displayName(); }
        public String unit() { return unitOverride != null ? unitOverride : entry.unitText(); }
    }

    public record Lines(String header, String format, String free, String statusOk, String statusNo,
                        String protection, Map<String, String> protectNames) {}

    /** 파괴/하락을 막아주는 보호 아이템 */
    public record Protection(String id, CustomItems.Def item, int amount, Set<String> protects,
                             int min, int max, Set<String> groups, String name) {
        public boolean appliesTo(String group, int target) {
            return target >= min && target <= max && (groups.isEmpty() || groups.contains(group));
        }
    }

    private record Range(int min, int max, List<CostSpec> costs) {}

    private static final class Table {
        private final List<Range> ranges = new ArrayList<>();

        List<CostSpec> find(int target) {
            for (Range r : ranges) if (target >= r.min() && target <= r.max()) return r.costs();
            return null;
        }
    }

    public static final CostConfig EMPTY = new CostConfig(false, new Table(), Map.of(), Map.of(),
            new Lines("", "<name>", "", "", "", "", Map.of()), CustomItems.EMPTY, List.of());

    private final boolean enabled;
    private final Table defaults;
    private final Map<String, Table> groups;
    private final Map<String, Double> refund;
    private final Lines lines;
    private final CustomItems items;
    private final List<Protection> protections;

    private CostConfig(boolean enabled, Table defaults, Map<String, Table> groups, Map<String, Double> refund,
                       Lines lines, CustomItems items, List<Protection> protections) {
        this.enabled = enabled;
        this.defaults = defaults;
        this.groups = groups;
        this.refund = refund;
        this.lines = lines;
        this.items = items;
        this.protections = protections;
    }

    public boolean enabled() { return enabled; }
    public Lines lines() { return lines; }
    public CustomItems items() { return items; }

    /** costs.yml 에서 참조하는 그룹 이름들 (설정 검증용) */
    public Set<String> groupNames() {
        Set<String> out = new HashSet<>(groups.keySet());
        for (Protection p : protections) out.addAll(p.groups());
        return out;
    }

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

    /** 이 그룹/목표 단계에 적용되는 보호 아이템 */
    public List<Protection> protectionsFor(ForceConfig.Rule rule, int target) {
        if (!enabled || protections.isEmpty()) return List.of();
        List<Protection> out = new ArrayList<>();
        for (Protection p : protections) if (p.appliesTo(rule.name(), target)) out.add(p);
        return out;
    }

    // ------------------------------------------------------------ load
    public static CostConfig load(Logger log, ConfigurationSection yaml, boolean warn) {
        boolean enabled = yaml.getBoolean("enabled", true);
        CustomItems items = CustomItems.load(log, yaml.getConfigurationSection("items"));

        Map<String, Double> refund = new HashMap<>();
        ConfigurationSection rs = sec(yaml, "refund");
        for (String k : List.of("success", "fail", "down", "destroy")) refund.put(k, rs.getDouble(k, 0));

        ConfigurationSection ls = sec(yaml, "lines");
        Map<String, String> names = new HashMap<>(Map.of("destroy", "파괴", "down", "하락"));
        ConfigurationSection pn = ls.getConfigurationSection("protect-names");
        if (pn != null) for (String k : pn.getKeys(false)) names.put(k.toLowerCase(Locale.ROOT), pn.getString(k, k));
        Lines lines = new Lines(ls.getString("header", ""),
                ls.getString("format", "<gray>- <name> <white><amount><unit> <status>"),
                ls.getString("free", ""), ls.getString("status-ok", "<green>✔"), ls.getString("status-no", "<red>✘"),
                ls.getString("protection", "<aqua>보호: <name> <white>x<amount> <gray>(보유 <have>) <dark_gray>- <protects> 방지"),
                names);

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
        return new CostConfig(enabled, def, groups, refund, lines, items, protections(yaml, items, log));
    }

    private static List<Protection> protections(ConfigurationSection yaml, CustomItems items, Logger log) {
        List<Protection> out = new ArrayList<>();
        ConfigurationSection ps = yaml.getConfigurationSection("protections");
        if (ps == null) return out;
        for (String id : ps.getKeys(false)) {
            ConfigurationSection e = ps.getConfigurationSection(id);
            if (e == null || !e.getBoolean("enabled", true)) continue;
            try {
                CustomItems.Def def;
                if (e.contains("item")) {
                    def = items.get(e.getString("item", ""));
                    if (def == null) throw new IllegalArgumentException("정의되지 않은 커스텀 아이템: " + e.getString("item"));
                } else {
                    def = CustomItems.parseDef(id, e);
                }
                Set<String> protects = new HashSet<>();
                for (String s : e.getStringList("protects")) protects.add(s.trim().toLowerCase(Locale.ROOT));
                if (protects.isEmpty()) protects.add("destroy");
                int[] r = e.contains("levels") ? range(e.getString("levels", "")) : new int[]{1, Integer.MAX_VALUE};
                if (r == null) throw new IllegalArgumentException("levels 형식이 올바르지 않습니다: " + e.getString("levels"));
                String name = e.getString("name", def.name() != null ? def.name()
                        : "<lang:" + def.material().translationKey() + ">");
                out.add(new Protection(id, def, Math.max(1, e.getInt("amount", 1)), protects, r[0], r[1],
                        new HashSet<>(e.getStringList("groups")), name));
            } catch (RuntimeException ex) {
                log.warning("[costs.yml] protections." + id + " 설정 오류: " + ex.getMessage());
            }
        }
        return out;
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
