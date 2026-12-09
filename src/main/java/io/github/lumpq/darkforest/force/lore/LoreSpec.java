package io.github.lumpq.darkforest.force.lore;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * lore 표시 설정 (효과 yml 의 lore 섹션). null 인 값은 상위 설정/기본값을 사용합니다.
 * 우선순위: targets.<그룹>.lore  >  파일 최상단 lore  >  효과 클래스의 defaultLore()  >  force.yml 의 lore 설정
 *  color      : 이름 색 (<namecolor> 태그). 예) "light_purple", "#FF55FF"
 *  valueColor : 수치 색 (<valuecolor> 태그)
 */
public record LoreSpec(Boolean show, String name, String line, String lockedLine, String unit, Integer decimals, Double scale, List<String> description, String color, String valueColor) {
    public static final LoreSpec EMPTY = new LoreSpec(null, null, null, null, null, null, null, null, null, null);

    public static LoreSpec parse(ConfigurationSection s) {
        if (s == null) return EMPTY;
        List<String> desc = null;
        if (s.isList("description")) desc = s.getStringList("description");
        else if (s.isString("description")) desc = List.of(s.getString("description", ""));
        return new LoreSpec(
                s.contains("show") ? s.getBoolean("show") : null,
                s.getString("name"), s.getString("line"), s.getString("locked-line"), s.getString("unit"),
                s.contains("decimals") ? s.getInt("decimals") : null,
                s.contains("scale") ? s.getDouble("scale") : null,
                desc, s.getString("color"), s.getString("value-color"));
    }

    /** this 의 값이 우선, 비어 있으면 base 의 값 */
    public LoreSpec over(LoreSpec base) {
        return new LoreSpec(pick(show, base.show), pick(name, base.name), pick(line, base.line), pick(lockedLine, base.lockedLine), pick(unit, base.unit), pick(decimals, base.decimals), pick(scale, base.scale), pick(description, base.description), pick(color, base.color), pick(valueColor, base.valueColor));
    }

    private static <T> T pick(T a, T b) { return a != null ? a : b; }

    public boolean shown() { return show != null && !show; }
    public String unitOrEmpty() { return unit == null ? "" : unit; }
    public int decimalsOrDefault() { return decimals == null ? 2 : Math.max(0, decimals); }
    public double scaleOrOne() { return scale == null ? 1.0 : scale; }
    public List<String> descriptionOrEmpty() { return description == null ? List.of() : description; }
}
