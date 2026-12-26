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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** 기본 runes.yml 의 룬, 얻는 곳, 균형 */
class RuneBookTest {
    private static final Path RESOURCES = Path.of("../darkforest-plugin/src/main/resources");
    private final ConfigurationSection root = YamlConfiguration.loadConfiguration(RESOURCES.resolve("runes.yml").toFile()).getConfigurationSection("runes");
    private final RuneBook book = new RuneBook(root);

    private static final Set<String> EPIC = Set.of("void", "creation", "space", "destruction", "war", "devour", "time", "chaos", "fate", "order", "life");
    private static final Set<String> RARE = Set.of("blood", "light", "dark", "gravity", "soul");

    @Test
    void basicElementsRiseFromCommonToLegendary() {
        assertEquals(List.of("flame", "thunder", "wind", "earth", "frost", "poison", "steel", "water", "blood", "light", "dark", "gravity", "soul", "void", "creation", "space", "destruction", "war", "devour", "time", "chaos", "fate", "order", "life"), book.elements().stream().map(Element::id).toList());
        for (Element element : book.elements()) if (!RARE.contains(element.id()) && !EPIC.contains(element.id())) {
            assertEquals(List.of(Grade.COMMON, Grade.RARE, Grade.EPIC, Grade.LEGENDARY), element.grades(), element.id());
            assertNull(book.rune(element.id() + ":legendary").next());
            assertNull(book.rune(element.id() + ":mythic"));
        }
        for (String id : EPIC) assertEquals(List.of(Grade.EPIC, Grade.LEGENDARY, Grade.MYTHIC, Grade.GENESIS), book.rune(id).element().grades(), id);
        for (String id : RARE) assertEquals(List.of(Grade.RARE, Grade.EPIC, Grade.LEGENDARY, Grade.MYTHIC), book.rune(id).element().grades(), id);
        for (String id : book.ids()) { // 올릴 수 있는 룬에는 모두 비용이 있음
            Rune next = book.rune(id).next();
            if (next != null) assertTrue(root.getDouble("upgrade.grades." + next.grade().key() + ".chance") > 0, id);
        }
        for (Grade grade : Grade.values()) assertNotNull(root.getString("grades." + grade.key() + ".name"), grade.key());
    }

    @Test
    void higherGradesKeepLowerEffects() {
        assertEquals(0.25, book.rune("flame:common").number("damage"));
        assertEquals(0.5, book.rune("flame:rare").number("damage"));
        Rune legendary = book.rune("FLAME:legendary");
        assertEquals(1.1, legendary.number("damage"));
        assertEquals(100, legendary.ticks("duration"));
        assertEquals(6, book.rune("void:legendary").number("sever-every") * 2, "적지 않은 값은 낮은 등급의 것을 이어받음");
        assertFalse(book.rune("flame:rare").has("spread-targets"));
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
        assertEquals(List.of("화상 · 공격 적중 시", "고정 피해: 1초마다 0.5", "지속 시간: 4초"), lines(book.rune("flame:rare")));
        assertEquals(List.of("감전 · 공격 적중 시", "추가 고정 피해: 입힌 피해의 18%", "경직: 3번째 공격마다 0.15초"), lines(book.rune("thunder:epic")));
        assertEquals("받는 피해: -2.75% (4부위 -11%)", lines(book.rune("steel:rare")).get(1));
        assertEquals(List.of("흡혈 · 공격 적중 시", "체력 회복: 입힌 피해의 12%"), lines(book.rune("blood:rare")));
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
        assertEquals(7, set.sum("block"), 1e-9);
        assertEquals(36, set.sum("stance-reduce"), 1e-9);
        assertEquals(50, set.sum("stance-return"), 1e-9);
        assertEquals(5, set.sum("stance-max"), 1e-9);
        assertEquals(0.68, wet.sum("heal"), 1e-9);
        assertEquals(1.6, wet.sum("shield"), 1e-9);
        assertEquals(2, wet.sum("wave-damage"), 1e-9);
        assertEquals(0.9, wet.sum("wave-push"), 1e-9);
        Worn mixed = new Worn(List.of(book.rune("steel:common"), steel));
        assertEquals(5, mixed.sum("reduce"), 1e-9);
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
}
