package io.github.lumpq.darkforest.core.pylon;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.lumpq.darkforest.core.pylon.UpgradePlan.*;
import static org.junit.jupiter.api.Assertions.*;

class UpgradePlanTest {
    private static YamlConfiguration yaml(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new AssertionError(e);
        }
        return yaml;
    }

    private static final UpgradePlan TREE = UpgradePlan.tree(yaml("""
            core: { slot: 40, cost: [ { material: DIAMOND, amount: 10 } ], effects: { zone-size: 10 } }
            wide: { slot: 22, requires: [core], max-level: 3, cost-multiplier: 2, cost: [ { material: DIAMOND, amount: 16 }, { levels: 5 } ], effects: { zone-size: 5, gifts-per-hour: { dust: 1.5 } } }
            both: { slot: 1, requires: [core, wide], effects: { family-effects: ["speed:2"] } }
            any: { slot: 3, requires-any: [wide, both] }
            lost: { slot: 5, requires: [nothing] }
            """));

    @Test
    void unlocksByRequirements() {
        assertTrue(TREE.nodes().get("core").open(Map.of()));
        assertFalse(TREE.nodes().get("wide").open(Map.of()));
        assertFalse(TREE.nodes().get("both").open(Map.of("core", 1)));
        assertTrue(TREE.nodes().get("both").open(Map.of("core", 1, "wide", 1)));
        assertFalse(TREE.nodes().get("any").open(Map.of("core", 1)));
        assertTrue(TREE.nodes().get("any").open(Map.of("both", 1)));
        assertEquals(List.of("lost: 없는 항목이 조건에 있어 해금할 수 없습니다: nothing"), TREE.problems());
    }

    @Test
    void addsEffectsAndScalesCost() {
        Map<String, Integer> owned = Map.of("core", 1, "wide", 2, "both", 1, "removed", 9);
        assertEquals(20, TREE.number(owned, "zone-size"));
        assertEquals(3, TREE.number(owned, "gifts-per-hour.dust"));
        assertEquals(java.util.Set.of("dust"), TREE.suffixes("gifts-per-hour."));
        assertEquals(List.of("speed:2"), TREE.list(owned, "family-effects"));
        assertEquals(0, TREE.number(Map.of(), "zone-size"));
        assertEquals(List.of(64, 20), TREE.nodes().get("wide").costAt(3).stream().map(Cost::amount).toList());
        assertTrue(TREE.nodes().get("wide").costAt(1).get(1).levels());
    }

    @Test
    void finalNodeAppearsOnlyAtMaximum() {
        UpgradePlan plan = UpgradePlan.tree(yaml("a: { slot: 1, max-level: 2 }\nb: { slot: 2 }\nend: { slot: 3, final: true, requires: [b], effects: { last-stand: 1 } }\n"));
        Node end = plan.nodes().get("end");
        assertFalse(plan.visible(end, Map.of("a", 1, "b", 1)), "a를 최대로 올리지 않음");
        assertFalse(plan.open(end, Map.of("a", 1, "b", 1)));
        assertTrue(plan.links(Map.of("b", 1)).isEmpty(), "숨은 항목으로 가는 선도 그리지 않음");
        assertTrue(plan.visible(end, Map.of("a", 2, "b", 1)) && plan.open(end, Map.of("a", 2, "b", 1)));
        assertFalse(plan.links(Map.of("a", 2, "b", 1)).isEmpty());
        assertEquals(1, plan.number(Map.of("a", 2, "b", 1, "end", 1), "last-stand"));
    }

    @Test
    void reportsCyclesAndSharedSlots() {
        assertEquals(2, UpgradePlan.tree(yaml("a: { slot: 1, requires: [b] }\nb: { slot: 2, requires: [a] }\n")).problems().size());
        UpgradePlan shared = UpgradePlan.tree(yaml("a: { slot: 1 }\nb: { slot: 1 }\nc: { slot: 99 }\nd: { slot: 2, enabled: false }\n"));
        assertEquals(java.util.Set.of("a"), shared.nodes().keySet());
        assertEquals(2, shared.problems().size());
    }

    @Test
    void levelsFollowTheirOrder() {
        UpgradePlan plan = UpgradePlan.levels(yaml("\"1\": { effects: { zone-size: 10 } }\n\"2\": { effects: { zone-size: 20 } }\n\"3\": {}\n"));
        assertFalse(plan.tree());
        assertFalse(plan.nodes().get("2").open(Map.of()));
        assertTrue(plan.nodes().get("2").open(Map.of("1", 1)));
        assertEquals(2, plan.reached(Map.of("1", 1, "2", 1)));
        assertEquals(30, plan.number(Map.of("1", 1, "2", 1), "zone-size"));
    }

    @Test
    void linksTurnInTheRowBeforeTheChild() {
        Map<Integer, Integer> links = new LinkedHashMap<>();
        UpgradePlan.route(links, 40, 20, LIT); // 5번째 줄 가운데 → 3번째 줄, 두 칸 왼쪽
        assertEquals(Map.of(40, NORTH | LIT, 31, SOUTH | WEST | LIT, 30, EAST | WEST | LIT, 29, EAST | NORTH | LIT, 20, SOUTH | LIT), links);
        Map<Integer, Integer> straight = new LinkedHashMap<>();
        UpgradePlan.route(straight, 0, 2, 0);
        assertEquals(Map.of(0, EAST, 1, EAST | WEST, 2, WEST), straight);
    }
}
