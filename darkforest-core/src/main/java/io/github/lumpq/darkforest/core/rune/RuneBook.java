package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.rune.RuneGrade;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** runes.yml 의 종류, 속성, 등급마다의 수치. 높은 등급은 낮은 등급의 효과를 모두 가짐 */
final class RuneBook {
    /** 갑옷 한 벌의 부위 수 */
    static final int ARMOR_PIECES = 4;
    /** 설명에 적는 수치. &lt;이름&gt; 또는 갑옷 한 벌의 합계인 &lt;이름*4&gt; */
    private static final Pattern VALUE = Pattern.compile("<([a-z-]+)(?:\\*(\\d))?>");

    enum Grade {
        COMMON, RARE, EPIC, LEGENDARY, MYTHIC, GENESIS;

        String key() { return name().toLowerCase(Locale.ROOT); }

        /** @return 그런 등급이 없으면 null */
        static Grade parse(String name) {
            for (Grade grade : values()) if (grade.key().equalsIgnoreCase(name.trim())) return grade;
            return null;
        }
    }

    /**
     * @param kinds 새길 수 있는 장비의 종류: weapon, bow, armor
     * @param groups 그 종류에 드는 items.yml 의 장비 그룹
     * @param grades 수치가 적힌 등급. 낮은 것부터
     */
    record Element(String id, String name, List<String> kinds, Set<String> groups, List<Grade> grades) {}

    /** 설명 한 묶음. 줄마다 이름과 값 */
    record Skill(String name, String when, List<String[]> stats) {}

    /** 속성과 등급이 정해진 룬 하나 */
    record Rune(RuneBook book, Element element, Grade grade) {
        String id() { return element.id() + ":" + grade.key(); }

        /** 공개 API의 룬 */
        io.github.lumpq.darkforest.rune.Rune view() { return new io.github.lumpq.darkforest.rune.Rune(element.id(), RuneGrade.valueOf(grade.name())); }

        boolean is(String id) { return element.id().equals(id); }

        /** @return 다음 등급의 룬. 가장 높은 등급이면 null */
        Rune next() {
            int at = element.grades().indexOf(grade) + 1;
            return at >= element.grades().size() ? null : new Rune(book, element, element.grades().get(at));
        }

        /** 이 등급까지의 등급들 */
        List<Grade> reached() { return element.grades().subList(0, element.grades().indexOf(grade) + 1); }

        private ConfigurationSection level(Grade level) { return book.root.getConfigurationSection("elements." + element.id() + ".levels." + level.key()); }

        /** 이 등급까지 적힌 값 가운데 가장 높은 등급의 것이 있는 곳. 없으면 null */
        private ConfigurationSection holder(String key) {
            for (Grade level : reached().reversed()) if (level(level).contains(key)) return level(level);
            return null;
        }

        /** 이 등급에서 쓸 수 있는 효과인지 */
        boolean has(String key) { return holder(key) != null; }

        double number(String key) {
            ConfigurationSection s = holder(key);
            return s == null ? 0 : Math.max(0, s.getDouble(key));
        }

        /** stance-every 처럼 재사용 대기를 뜻하는 이름과 횟수를 뜻하는 이름이 겹치지 않게 하려고 횟수는 -every 또는 -hits 로 읽음 */
        double times(String skill) { return number(has(skill + "-hits") ? skill + "-hits" : skill + "-every"); }

        int whole(String key) { return (int) Math.round(number(key)); }
        int ticks(String key) { return (int) Math.round(number(key) * 20); }
        long millis(String key) { return Math.round(number(key) * 1000); }

        boolean flag(String key) {
            ConfigurationSection s = holder(key);
            return s != null && s.getBoolean(key);
        }

        /** 이 등급의 최종 수치로 채운 설명. 아직 얻지 못한 효과는 빠짐 */
        List<Skill> skills() {
            List<Skill> out = new ArrayList<>();
            for (Map<?, ?> raw : book.root.getMapList("elements." + element.id() + ".skills")) {
                if (!met(raw.get("needs"))) continue;
                List<String[]> stats = new ArrayList<>();
                if (raw.get("stats") instanceof List<?> lines) for (Object line : lines) {
                    String[] parts = String.valueOf(line).split("\\|", 3); // 이름|값|조건
                    if (parts.length >= 2 && (parts.length < 3 || met(parts[2]))) stats.add(new String[] {parts[0].trim(), fill(parts[1].trim())});
                }
                out.add(new Skill(Objects.toString(raw.get("name"), ""), fill(Objects.toString(raw.get("when"), "")), stats));
            }
            return out;
        }

        /** @param condition 값의 이름. 앞에 ! 를 붙이면 그 값이 없을 때 */
        private boolean met(Object condition) {
            String key = condition == null ? "" : String.valueOf(condition).trim();
            return key.isEmpty() || (key.startsWith("!") ? !has(key.substring(1)) : has(key));
        }

        private String fill(String text) {
            return VALUE.matcher(text).replaceAll(found -> has(found.group(1)) ? RuneBook.number(number(found.group(1)) * (found.group(2) == null ? 1 : Integer.parseInt(found.group(2)))) : java.util.regex.Matcher.quoteReplacement(found.group()));
        }
    }

    /** 몸에 지닌 같은 속성의 룬. 갑옷은 부위마다의 수치를 더함 */
    record Worn(List<Rune> pieces) {
        /** 등급이 가장 높은 것. 더하지 않는 값(시간, 횟수)은 이 룬을 따름 */
        Rune top() { return pieces.stream().max(java.util.Comparator.comparing(Rune::grade)).orElseThrow(); }

        boolean has(String key) { return pieces.stream().anyMatch(rune -> rune.has(key)); }
        double sum(String key) { return pieces.stream().mapToDouble(rune -> rune.number(key)).sum(); }
    }

    private final ConfigurationSection root;
    private final Map<String, Element> elements = new LinkedHashMap<>();

    RuneBook(ConfigurationSection root) {
        this.root = root;
        ConfigurationSection s = root.getConfigurationSection("elements");
        if (s != null) for (String id : s.getKeys(false)) {
            List<Grade> grades = new ArrayList<>();
            for (Grade grade : Grade.values()) if (s.isConfigurationSection(id + ".levels." + grade.key())) grades.add(grade);
            if (grades.isEmpty()) continue;
            List<String> kinds = s.isList(id + ".kind") ? s.getStringList(id + ".kind") : List.of(s.getString(id + ".kind", "weapon"));
            Set<String> groups = new LinkedHashSet<>();
            for (String kind : kinds) groups.addAll(groups(kind));
            elements.put(id.toLowerCase(Locale.ROOT), new Element(id.toLowerCase(Locale.ROOT), s.getString(id + ".name", id), List.copyOf(kinds), groups, List.copyOf(grades)));
        }
    }

    /** 그 종류에 드는 장비 그룹 */
    List<String> groups(String kind) { return root.getStringList("kinds." + kind + ".groups"); }

    List<Element> elements() { return List.copyOf(elements.values()); }

    /** @param id 속성:등급. 등급을 생략하면 가장 낮은 등급. 없는 룬이면 null */
    Rune rune(String id) {
        if (id == null) return null;
        String[] parts = id.toLowerCase(Locale.ROOT).split(":", 2);
        Element element = elements.get(parts[0]);
        if (element == null) return null;
        Grade grade = parts.length == 1 ? element.grades().getFirst() : Grade.parse(parts[1]);
        return grade == null || !element.grades().contains(grade) ? null : new Rune(this, element, grade);
    }

    List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Element element : elements.values()) for (Grade grade : element.grades()) out.add(element.id() + ":" + grade.key());
        return out;
    }

    static String number(double value) { return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
}
