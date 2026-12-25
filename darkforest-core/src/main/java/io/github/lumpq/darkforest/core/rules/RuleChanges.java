package io.github.lumpq.darkforest.core.rules;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 이전에 알린 규칙과 지금 규칙을 비교해 패치 내용을 만듭니다. */
final class RuleChanges {
    /** 창의 모양이나 문구처럼 규칙이 아닌 항목 */
    private static final Set<String> COSMETIC = Set.of("lore", "lines", "display", "messages", "message", "name", "sound", "sounds", "particle", "particles", "header", "format", "text", "texture", "slot", "color",
            "unit", "decimals", "scale", "description", "glow", "effects-origin");
    private static final Map<String, String> LABELS = Map.ofEntries(Map.entry("count", "슬롯"), Map.entry("initial", "처음"), Map.entry("max", "최대"), Map.entry("min", "최소"), Map.entry("enchants", "인챈트 후보"),
            Map.entry("curses", "저주"), Map.entry("roll", "다시 뽑기"), Map.entry("lock", "고정"), Map.entry("unlock", "고정 해제"), Map.entry("costs", "비용"), Map.entry("cost", "비용"), Map.entry("amount", "수량"),
            Map.entry("enabled", "사용"), Map.entry("targets", "대상"), Map.entry("total", "최대 강화 때 수치"), Map.entry("attributes", "능력치"), Map.entry("skills", "특수 능력"), Map.entry("groups", "장비 그룹"),
            Map.entry("chance", "확률"), Map.entry("weight", "뽑힐 비중"), Map.entry("restrictions", "사용 제한"), Map.entry("growth", "슬롯이 늘어날 확률"), Map.entry("effects", "효과"), Map.entry("tree", "강화 트리"),
            Map.entry("levels", "단계"), Map.entry("max-level", "최대 단계"), Map.entry("enhance", "강화"), Map.entry("enchant", "인챈트"), Map.entry("protections", "보호 아이템"), Map.entry("interval-seconds", "간격(초)"),
            Map.entry("items", "아이템"), Map.entry("price", "가치"), Map.entry("default", "기본"));

    private RuleChanges() {}

    static Map<String, String> flat(List<RuleBook.Section> sections) {
        Map<String, String> out = new LinkedHashMap<>();
        for (RuleBook.Section section : sections) for (RuleBook.Rule rule : section.rules()) out.put(rule.id(), rule.text());
        return out;
    }

    /** 문장으로 풀어 쓰지 않은 값. 이름은 "title › 항목 › 항목" */
    static void details(Map<String, String> out, String title, ConfigurationSection source, String... roots) {
        if (source != null) for (String root : roots) {
            ConfigurationSection section = source.getConfigurationSection(root);
            String name = title + " › " + label(root.substring(root.lastIndexOf('.') + 1));
            if (section != null) walk(out, name, section);
            else if (source.get(root) != null) out.put(name, value(source.get(root)));
        }
    }

    private static void walk(Map<String, String> out, String name, ConfigurationSection section) {
        for (String key : section.getKeys(false)) {
            if (COSMETIC.contains(key)) continue;
            ConfigurationSection child = section.getConfigurationSection(key);
            if (child != null) walk(out, name + " › " + label(key), child);
            else if (section.get(key) != null) out.put(name + " › " + label(key), value(section.get(key)));
        }
    }

    private static String label(String key) { return LABELS.getOrDefault(key, key); }

    private static String value(Object value) {
        String text = value instanceof Boolean on ? on ? "켜짐" : "꺼짐" : value instanceof Number number ? RuleBook.number(number.doubleValue())
                : value instanceof List<?> list ? list.isEmpty() ? "없음" : String.join(", ", list.stream().map(RuleChanges::value).toList())
                : value instanceof Map<?, ?> map ? String.join(" ", map.entrySet().stream().filter(entry -> !COSMETIC.contains(String.valueOf(entry.getKey()))).map(entry -> label(String.valueOf(entry.getKey())) + " " + value(entry.getValue())).toList()) : String.valueOf(value);
        text = RuleBook.plain(text);
        return text.length() > 150 ? text.substring(0, 150) + "…" : text.isEmpty() ? "없음" : text;
    }

    /**
     * @param titles 규칙 ID의 앞부분(구역 ID) → 구역 제목
     * @return 구역 제목 → 바뀐 내용. 바뀐 것이 없으면 비어 있음
     */
    static Map<String, List<String>> of(Map<String, String> before, Map<String, String> after, Map<String, String> titles) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        Map<String, String> all = new LinkedHashMap<>(after);
        before.forEach(all::putIfAbsent);
        for (String id : all.keySet()) {
            String old = before.get(id);
            String now = after.get(id);
            if (Objects.equals(old, now)) continue;
            String section = id.substring(0, Math.max(0, id.indexOf('.')));
            List<String> lines = out.computeIfAbsent(titles.getOrDefault(section, section), key -> new ArrayList<>());
            if (old == null) lines.add("➕ " + now);
            else if (now == null) lines.add("➖ 더 이상 적용하지 않음: " + old);
            else lines.add("🔄 " + now + "\n　　이전: " + old);
        }
        return out;
    }

    static List<String> details(Map<String, String> before, Map<String, String> after) {
        List<String> out = new ArrayList<>();
        Map<String, String> all = new LinkedHashMap<>(after);
        before.forEach(all::putIfAbsent);
        for (String name : all.keySet()) {
            String old = before.get(name);
            String now = after.get(name);
            if (!Objects.equals(old, now)) out.add(old == null ? "➕ " + name + ": " + now : now == null ? "➖ " + name : "🔄 " + name + ": " + old + " → " + now);
        }
        return out;
    }
}
