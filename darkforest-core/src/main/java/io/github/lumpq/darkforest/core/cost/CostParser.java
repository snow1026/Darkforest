package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.cost.CostRegistry;
import io.github.lumpq.darkforest.cost.CostType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/** 비용 설정(YAML)을 CostSpec 으로 읽는 공용 파서 */
public final class CostParser {
    private CostParser() {}

    /** "단계 범위 → 비용 목록" 표 읽기 (키는 "7" 또는 "1-5") */
    public static CostTable table(ConfigurationSection s, Logger log, CustomItems items, boolean warn, String where, CostRegistry registry) {
        CostTable t = new CostTable();
        if (s == null) return t;
        for (String key : s.getKeys(false)) {
            int[] r = range(key);
            if (r == null) {
                log.warning("[" + where + "] 단계 키를 읽을 수 없습니다: " + key);
                continue;
            }
            t.add(r[0], r[1], entries(s, key, log, items, warn, where, registry));
        }
        return t;
    }

    /** s 의 key 항목(목록 또는 단일 섹션)을 비용 목록으로 읽기 */
    public static List<CostSpec> entries(ConfigurationSection s, String key, Logger log, CustomItems items, boolean warn, String where, CostRegistry registry) {
        List<ConfigurationSection> raw = new ArrayList<>();
        if (s.isList(key)) {
            for (Map<?, ?> m : s.getMapList(key)) raw.add(toSection(m));
        } else if (s.isConfigurationSection(key)) {
            raw.add(s.getConfigurationSection(key));
        }
        List<CostSpec> out = new ArrayList<>();
        for (ConfigurationSection e : raw) out.add(spec(e, log, items, warn, where + " " + key, registry));
        return out;
    }

    /** 비용 항목 하나 읽기. 알 수 없거나 꺼진 종류는 조용히 공짜가 되지 않도록 "지불 불가"로 처리 */
    public static CostSpec spec(ConfigurationSection e, Logger log, CustomItems items, boolean warn, String where, CostRegistry registry) {
        String type = e.getString("type", "item");
        CostType t = registry.get(type);
        if (t == null || !registry.isEnabled(t)) {
            if (warn) log.warning("[" + where + "] 사용할 수 없는 비용 종류: " + type);
            return new CostSpec(new Unavailable(type), e.getString("name"), e.getString("unit"));
        }
        try {
            return new CostSpec(t.parse(e, items), e.getString("name"), e.getString("unit"));
        } catch (RuntimeException ex) {
            log.warning("[" + where + "] '" + type + "' 설정 오류: " + ex.getMessage());
            return new CostSpec(new Unavailable(type), e.getString("name"), e.getString("unit"));
        }
    }

    public static ConfigurationSection toSection(Map<?, ?> m) {
        Map<String, Object> copy = new LinkedHashMap<>();
        m.forEach((k, v) -> copy.put(String.valueOf(k), v));
        return new MemoryConfiguration().createSection("e", copy);
    }

    /** "7" -> [7,7], "1-5" -> [1,5]. 형식이 틀리면 null */
    public static int[] range(String key) {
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

    /** 항상 지불할 수 없는 비용 (식 오류 등으로 비용을 계산할 수 없을 때) */
    public static CostEntry unavailable(String type) { return new Unavailable(type); }

    /** 알 수 없거나 비활성화된 비용 종류: 항상 지불 불가 */
    private record Unavailable(String type) implements CostEntry {
        @Override public String type() { return type; }
        @Override public String displayName() { return "<red>사용 불가 비용(" + type + ")"; }
        @Override public String amountText() { return "-"; }
        @Override public boolean has(CostContext ctx) { return false; }
        @Override public String haveText(CostContext ctx) { return "-"; }
        @Override public boolean take(CostContext ctx) { return false; }
    }
}
