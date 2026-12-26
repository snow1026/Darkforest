package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Element;
import io.github.lumpq.darkforest.core.rune.RuneBook.Grade;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** 기본 runes.yml 의 룬, 얻는 곳, 균형 */
class RuneBookTest {
    private static final Path RESOURCES = Path.of("../darkforest-plugin/src/main/resources");
    private final ConfigurationSection root = YamlConfiguration.loadConfiguration(RESOURCES.resolve("runes.yml").toFile()).getConfigurationSection("runes");
    private final RuneBook book = new RuneBook(root);

    @Test
    void basicElementsRiseFromCommonToLegendary() {
        assertEquals(List.of("flame", "thunder", "wind", "earth", "frost", "poison", "steel", "water", "blood"), book.elements().stream().map(Element::id).toList());
        for (Element element : book.elements()) if (!element.id().equals("blood")) {
            assertEquals(List.of(Grade.COMMON, Grade.RARE, Grade.EPIC, Grade.LEGENDARY), element.grades(), element.id());
            assertNull(book.rune(element.id() + ":legendary").next());
            assertNull(book.rune(element.id() + ":mythic"));
        }
        assertEquals(List.of(Grade.RARE, Grade.EPIC, Grade.LEGENDARY, Grade.MYTHIC), book.rune("blood").element().grades());
        for (String id : book.ids()) { // 올릴 수 있는 룬에는 모두 비용이 있음
            Rune next = book.rune(id).next();
            if (next != null) assertTrue(root.getDouble("upgrade.grades." + next.grade().key() + ".chance") > 0, id);
        }
        for (Grade grade : Grade.values()) assertNotNull(root.getString("grades." + grade.key() + ".name"), grade.key());
    }

    @Test
    void higherGradesKeepLowerEffects() {
        assertEquals(1, book.rune("flame:common").number("damage"));
        assertEquals(2, book.rune("flame:rare").number("damage"));
        Rune legendary = book.rune("FLAME:legendary");
        assertEquals(2, legendary.number("damage"));
        assertEquals(60, legendary.ticks("duration"));
        assertTrue(legendary.flag("true-damage"));
        assertFalse(book.rune("flame:rare").flag("true-damage"));
        assertFalse(book.rune("frost:epic").has("stacks"));
        assertEquals("flame:common", book.rune("flame").id());
        for (String unknown : new String[] {"", "strike+thunder+chain", "flame:", "flame:mythic", "none:common"}) assertNull(book.rune(unknown), unknown);
        assertNull(book.rune(null));
    }

    private static List<String> lines(Rune rune) {
        List<String> out = new ArrayList<>();
        for (RuneBook.Skill skill : rune.skills()) {
            out.add(skill.name() + " · " + skill.when());
            for (String[] stat : skill.stats()) out.add(stat[0] + ": " + stat[1]);
        }
        return out;
    }

    /** 설명에 값으로 바뀌지 않은 자리가 남지 않고, 등급이 오르면 달라져야 함 */
    @Test
    void descriptionsShowFinalNumbers() {
        for (String id : book.ids()) {
            Rune rune = book.rune(id);
            assertFalse(rune.skills().isEmpty(), id);
            for (String line : lines(rune)) assertFalse(line.contains("<") || line.contains("|"), id + ": " + line);
            if (rune.next() != null) assertNotEquals(lines(rune), lines(rune.next()), id);
        }
        assertEquals(List.of("화상 · 공격 적중 시", "피해: 1초마다 2", "지속 시간: 3초"), lines(book.rune("flame:rare")));
        assertEquals(List.of("화상 · 공격 적중 시", "고정 피해: 1초마다 2", "지속 시간: 3초"), lines(book.rune("flame:epic")));
        assertEquals(List.of("감전 · 공격 적중 시", "추가 피해: 2", "경직: 0.1초"), lines(book.rune("thunder:epic")));
        assertEquals("받는 피해: -3.75% (4부위 -15%)", lines(book.rune("steel:rare")).get(1));
        assertEquals(List.of("흡혈 · 공격 적중 시", "체력 회복: 입힌 피해의 5%"), lines(book.rune("blood:rare")));
    }

    /** 종류마다 새길 수 있는 장비가 겹치지 않음 */
    @Test
    void everyRuneBelongsToOneKind() {
        assertEquals(Set.of("bow", "crossbow"), book.rune("frost").element().groups());
        assertEquals(Set.of("helmet", "chestplate", "leggings", "boots"), book.rune("steel").element().groups());
        assertTrue(book.rune("blood").element().groups().contains("sword"));
        Set<String> kinds = new HashSet<>();
        for (Element element : book.elements()) {
            assertEquals(1, element.kinds().size(), element.id());
            assertFalse(element.groups().isEmpty(), element.id());
            kinds.addAll(element.kinds());
        }
        assertEquals(root.getConfigurationSection("kinds").getKeys(false), kinds);
        for (String kind : kinds) for (String group : book.groups(kind)) assertTrue(root.contains("engrave.group-names." + group), group);
    }

    /** 갑옷 룬은 네 부위를 모두 새겼을 때 정한 위력이 나옴 */
    @Test
    void armorRunesAddUpToTheFullSet() {
        Rune steel = book.rune("steel:legendary"), water = book.rune("water:legendary");
        Worn set = new Worn(List.of(steel, steel, steel, steel)), wet = new Worn(List.of(water, water, water, water));
        assertEquals(15, set.sum("reduce"), 1e-9);
        assertEquals(10, set.sum("block"), 1e-9);
        assertEquals(40, set.sum("stance-reduce"), 1e-9);
        assertEquals(60, set.sum("stance-return"), 1e-9);
        assertEquals(8, set.sum("stance-max"), 1e-9);
        assertEquals(0.5, wet.sum("heal"), 1e-9);
        assertEquals(2, wet.sum("shield"), 1e-9);
        assertEquals(4, wet.sum("wave-damage"), 1e-9);
        assertEquals(0.9, wet.sum("wave-push"), 1e-9);
        Worn mixed = new Worn(List.of(book.rune("steel:common"), steel));
        assertEquals(6.25, mixed.sum("reduce"), 1e-9);
        assertEquals(Grade.LEGENDARY, mixed.top().grade());
    }

    @Test
    void armorFollowsVanilla() {
        assertEquals(7, RuneForce.armored(7, 0, 0), 1e-9);
        assertEquals(7 * (1 - 11.5 / 25), RuneForce.armored(7, 15, 0), 1e-9);
        assertEquals(1 * (1 - 19.75 / 25), RuneForce.armored(1, 20, 8), 1e-9);
    }

    @Test
    void structuresGiveRunesRarely() {
        ConfigurationSection structures = root.getConfigurationSection("loot.structures");
        assertEquals("hard", RuneLoot.match(structures, "chests/end_city_treasure").getName());
        assertEquals("hard", RuneLoot.match(structures, "chests/bastion_treasure").getName());
        assertEquals("other", RuneLoot.match(structures, "chests/bastion_other").getName());
        assertEquals("village", RuneLoot.match(structures, "chests/village/village_weaponsmith").getName());
        assertNull(RuneLoot.match(structures, "gameplay/fishing"));
        for (String id : structures.getKeys(false)) {
            ConfigurationSection s = structures.getConfigurationSection(id);
            double common = s.getDouble("chances.common"), rare = s.getDouble("chances.rare"), epic = s.getDouble("chances.epic");
            assertTrue(common <= 10 && rare <= common / 4 && epic > 0 && epic <= rare / 5, id);
            assertFalse(s.contains("chances.legendary"), id);
            assertEquals(Grade.EPIC, RuneLoot.pick(book, s, 0, 0).grade());
            assertEquals(Grade.RARE, RuneLoot.pick(book, s, epic, 0).grade());
            assertEquals("water:common", RuneLoot.pick(book, s, epic + rare + common - 1e-6, 0.9999).id());
            assertNull(RuneLoot.pick(book, s, epic + rare + common + 1e-6, 0));
        }
    }

    /** 철 갑옷을 입은 상대와 검으로 계속 싸울 때 1초에 더해지는 피해. 회복과 막은 피해도 같은 값으로 침 */
    private double value(Rune rune) {
        double hit = 7, rate = 1.6, armor = 15, plain = RuneForce.armored(hit, armor, 0);
        int set = rune.element().kinds().contains("armor") ? 4 : 1; // 갑옷은 네 부위를 모두 새긴 것으로 견줌
        return switch (rune.element().id()) {
            case "flame" -> (rune.flag("true-damage") ? rune.number("damage") : RuneForce.armored(rune.number("damage"), armor, 0))
                    + (rune.has("strike-hits") ? rune.number("strike-hits") * rune.number("strike-damage") / rune.number("strike-every") : 0);
            case "thunder" -> rate * RuneForce.armored(rune.number("damage"), armor, 0) + (rune.has("strikes") ? rune.number("strikes") * rune.number("strike-damage") * rate / rune.number("strike-every") : 0);
            case "poison" -> rune.number("stacks") * rune.number("damage") + (rune.has("burst-damage") ? rune.number("burst-damage") / rune.number("burst-every") : 0);
            case "earth" -> rate * (RuneForce.armored(hit, armor * (1 - rune.number("break") / 100), 0) - plain)
                    + (rune.has("spike-damage") ? rate / rune.number("spike-every") * RuneForce.armored(rune.number("spike-damage"), armor, 0) : 0)
                    + (rune.has("quake-damage") ? rune.number("quake-damage") / rune.number("quake-every") : 0);
            case "water" -> set * (rune.number("heal") + (rune.has("shield") ? rate / rune.number("wash-every") * rune.number("shield") : 0)
                    + (rune.has("wave-damage") ? (rune.number("wave-damage") + rune.number("wave-heal")) / rune.number("wave-every") : 0));
            case "steel" -> {
                double taken = rate * plain, stance = 0;
                if (rune.has("stance-hits")) {
                    double cycle = rune.number("stance-time") + rune.number("stance-every");
                    stance = taken * rune.number("stance-time") / cycle * (set * (rune.number("stance-reduce") - rune.number("reduce")) / 100 + (1 - set * rune.number("stance-reduce") / 100) * set * rune.number("stance-return") / 100);
                }
                yield taken * set * (rune.number("reduce") + rune.number("block")) / 100 + stance;
            }
            default -> -1; // 서리와 바람은 느려짐과 빨라짐이 주된 효과라 피해로 견줄 수 없음
        };
    }

    @Test
    void designedRunesStayNearTheGivenOnes() {
        for (Grade grade : new Grade[] {Grade.EPIC, Grade.LEGENDARY}) {
            Map<String, Double> values = new TreeMap<>();
            for (Element element : book.elements()) if (value(new Rune(book, element, grade)) >= 0) values.put(element.id(), value(new Rune(book, element, grade)));
            double given = Math.max(values.get("flame"), values.get("thunder"));
            for (String own : new String[] {"poison", "earth", "water"}) assertTrue(values.get(own) >= given * 0.5 && values.get(own) <= given, grade + " " + values);
        }
        for (Element element : book.elements()) if (value(new Rune(book, element, Grade.COMMON)) >= 0) {
            double before = 0;
            for (Grade grade : element.grades()) { // 등급이 오르면 반드시 강해짐
                double now = value(new Rune(book, element, grade));
                assertTrue(now >= before, element.id() + " " + grade);
                before = now;
            }
        }
    }
}
