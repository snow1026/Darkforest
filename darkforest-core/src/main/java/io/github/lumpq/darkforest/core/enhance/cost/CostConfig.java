package io.github.lumpq.darkforest.core.enhance.cost;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.common.CommonConfig;
import io.github.lumpq.darkforest.core.cost.*;
import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.pack.Pack;
import io.github.lumpq.darkforest.cost.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.*;
import java.util.logging.Logger;

/**
 * costs.yml 의 강화 구역과 공용 items.yml 을 읽은 결과.
 * 비용 항목/표/파서/커스텀 아이템은 enchant 와 함께 쓰는 io.github.lumpq.darkforest.api.common.cost 패키지에 있습니다.
 */
public final class CostConfig {

    /** 강화 창 lore 의 비용/보호 아이템 줄 형식 (비용 줄 형식은 common 의 CostLines 와 같은 키) */
    public record Lines(String header, String format, String free, String statusOk, String statusNo, String protection, Map<String, String> protectNames) {
        /** 비용 표시에 쓰는 공용 줄 형식 */
        public CostLines base() { return new CostLines(header, format, free, statusOk, statusNo); }
    }

    /** 파괴/하락을 막아주는 보호 아이템 */
    public record Protection(String id, CostItems.Def item, int amount, Set<String> protects, int min, int max, Set<String> groups, String name) {
        public boolean appliesTo(String group, int target) {
            return target >= min && target <= max && (groups.isEmpty() || groups.contains(group));
        }
    }

    public static final CostConfig EMPTY = new CostConfig(false, new CostTable(), Map.of(), Map.of(),
            new Lines("", "<name>", "", "", "", "", Map.of()), CustomItems.EMPTY, List.of());

    private final boolean enabled;
    private final CostTable defaults;
    private final Map<String, CostTable> groups;
    private final Map<String, Double> refund;
    private final Lines lines;
    private final CustomItems items;
    private final List<Protection> protections;

    private CostConfig(boolean enabled, CostTable defaults, Map<String, CostTable> groups, Map<String, Double> refund, Lines lines, CustomItems items, List<Protection> protections) {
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

    /** items.yml 의 custom: 섹션. 인챈트 비용에서도 같은 id 를 쓸 수 있습니다. */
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
    public List<CostSpec> costsFor(EnhanceConfig.Rule rule, int target) {
        if (!enabled) return List.of();
        CostTable g = groups.get(rule.name());
        List<CostSpec> r = g != null ? g.find(target) : null;
        if (r == null) r = defaults.find(target);
        return r == null ? List.of() : r;
    }

    /** 이 그룹/목표 단계에 적용되는 보호 아이템 */
    public List<Protection> protectionsFor(EnhanceConfig.Rule rule, int target) {
        if (!enabled || protections.isEmpty()) return List.of();
        List<Protection> out = new ArrayList<>();
        for (Protection p : protections) if (p.appliesTo(rule.name(), target)) out.add(p);
        return out;
    }

    // ------------------------------------------------------------ load
    public static CostConfig load(Logger log, ConfigurationSection yaml, ConfigurationSection itemYaml,
                                  boolean warn, Pack pack, CommonConfig commonConfig, Common common, CostRegistry registry) {
        ConfigurationSection enhance = sec(yaml, "enhance");
        boolean enabled = enhance.getBoolean("enabled", true);
        CustomItems items = CustomItems.load(log, itemYaml.getConfigurationSection("custom"), pack, common);

        Map<String, Double> refund = new HashMap<>();
        ConfigurationSection rs = sec(enhance, "refund");
        for (String k : List.of("success", "fail", "down", "destroy")) refund.put(k, rs.getDouble(k, 0));

        ConfigurationSection ls = sec(enhance, "lines");
        Map<String, String> names = new HashMap<>(Map.of("destroy", "파괴", "down", "하락"));
        ConfigurationSection pn = ls.getConfigurationSection("protect-names");
        if (pn != null) for (String k : pn.getKeys(false)) names.put(k.toLowerCase(Locale.ROOT), pn.getString(k, k));
        CostLines base = CostLines.parse(commonConfig.costLines(ls));
        Lines lines = new Lines(base.header(), base.format(), base.free(), base.statusOk(), base.statusNo(),
                ls.getString("protection", "<aqua>보호: <name> <white>x<amount> <gray>(보유 <have>) <dark_gray>- <protects> 방지"),
                names);

        ConfigurationSection costs = sec(enhance, "costs");
        CostTable def = CostParser.table(costs.getConfigurationSection("default"), log, items, warn, "costs.yml enhance.default", registry);
        Map<String, CostTable> groups = new HashMap<>();
        ConfigurationSection gs = costs.getConfigurationSection("groups");
        if (gs != null) {
            for (String key : gs.getKeys(false)) {
                CostTable t = CostParser.table(gs.getConfigurationSection(key), log, items, warn, "costs.yml enhance " + key, registry);
                for (String g : key.split(",")) groups.put(g.trim(), t);
            }
        }
        return new CostConfig(enabled, def, groups, refund, lines, items, protections(enhance, items, log));
    }

    private static List<Protection> protections(ConfigurationSection yaml, CustomItems items, Logger log) {
        List<Protection> out = new ArrayList<>();
        ConfigurationSection ps = yaml.getConfigurationSection("protections");
        if (ps == null) return out;
        for (String id : ps.getKeys(false)) {
            ConfigurationSection e = ps.getConfigurationSection(id);
            if (e == null || !e.getBoolean("enabled", true)) continue;
            try {
                CostItems.Def def;
                if (e.contains("item")) {
                    def = items.get(e.getString("item", ""));
                    if (def == null) throw new IllegalArgumentException("정의되지 않은 커스텀 아이템: " + e.getString("item"));
                } else {
                    def = items.parseInline(id, e);
                }
                Set<String> protects = new HashSet<>();
                for (String s : e.getStringList("protects")) protects.add(s.trim().toLowerCase(Locale.ROOT));
                if (protects.isEmpty()) protects.add("destroy");
                int[] r = e.contains("levels") ? CostParser.range(e.getString("levels", "")) : new int[]{1, Integer.MAX_VALUE};
                if (r == null) throw new IllegalArgumentException("levels 형식이 올바르지 않습니다: " + e.getString("levels"));
                String name = e.getString("name", def.name() != null ? def.name()
                        : "<lang:item." + DarkforestImpl.get().bridge().registries().materialKey(def.material())
                        .toString().replace(':', '.') + ">");
                out.add(new Protection(id, def, Math.max(1, e.getInt("amount", 1)), protects, r[0], r[1],
                        new HashSet<>(e.getStringList("groups")), name));
            } catch (RuntimeException ex) {
                log.warning("[costs.yml] protections." + id + " 설정 오류: " + ex.getMessage());
            }
        }
        return out;
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }
}
