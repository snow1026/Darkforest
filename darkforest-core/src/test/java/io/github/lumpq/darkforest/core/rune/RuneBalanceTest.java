package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Element;
import io.github.lumpq.darkforest.core.rune.RuneBook.Grade;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 룬의 위력과 비용의 균형. 기준은 +5~+10강 다이아몬드 장비를 갖춘 두 사람의 싸움(체력 50, 근접 1초에 4, 활 1초에 3.5의 피해)이고,
 * 모든 효과를 "1초에 더 주는 피해"로 바꿔 등급마다의 목표와 견줌
 */
class RuneBalanceTest {
    private static final Path RESOURCES = Path.of("../darkforest-plugin/src/main/resources");
    private final ConfigurationSection root = YamlConfiguration.loadConfiguration(RESOURCES.resolve("runes.yml").toFile()).getConfigurationSection("runes");
    private final YamlConfiguration items = YamlConfiguration.loadConfiguration(RESOURCES.resolve("items.yml").toFile());
    private final RuneBook book = new RuneBook(root);

    /** 등급마다 늘어나는 전투력(%). 무기는 주는 피해, 갑옷 한 벌은 버티는 시간 */
    private static final Map<Grade, Double> GOAL = new EnumMap<>(Map.of(Grade.COMMON, 5.0, Grade.RARE, 12.0, Grade.EPIC, 24.0, Grade.LEGENDARY, 42.0, Grade.MYTHIC, 67.0, Grade.GENESIS, 96.0));
    /** 1초에 맞히는 횟수와 한 번에 들어가는 피해 */
    private static final double MELEE = 1.6, BLOW = 2.5, SHOTS = 0.7, ARROW = 5, HURT = 1.6, TAKEN = 4;
    /** 느려지거나 빨라지는 1%, 상대가 움직이지 못하는 1초의 가치 */
    private static final double MOVE = 0.016, STOP = 4;

    /** 한 번 싸우는 시간 */
    private static final double FIGHT = 20;

    /** 한 번 싸우는 동안 평균으로 빼앗아 둔 횟수 */
    private static double stolen(Rune r, String most) {
        double out = 0;
        for (int i = 1; i <= r.whole(most); i++) out += Math.max(0, 1 - i * r.number("feed-every") / FIGHT);
        return out;
    }

    private static double every(Rune r, String skill, double rate) { return Math.max(r.times(skill) / rate, r.number(skill + "-wait")); }

    /** 1초에 더해지는 피해. 막은 피해와 회복도 같은 값으로 침 */
    private static double value(Rune r) {
        double melee = MELEE * BLOW, bow = SHOTS * ARROW;
        return switch (r.element().id()) {
            case "flame" -> r.number("damage") + (r.has("strike-hits") ? r.number("strike-hits") * r.number("strike-damage") / r.number("strike-every") : 0);
            case "thunder" -> melee * r.number("damage-percent") / 100 + (r.has("stun") ? r.number("stun") * STOP / every(r, "stun", MELEE) : 0)
                    + (r.has("strikes") ? r.number("strikes") * r.number("strike-damage") / every(r, "strike", MELEE) : 0);
            case "wind" -> {
                double rush = !r.has("rush-speed") ? 0 : r.number("rush-duration") / r.number("rush-every") * (r.number("rush-speed") * MOVE + melee * r.number("rush-attack") / 100) + r.number("gale-damage") / r.number("rush-every");
                yield melee * r.number("attack-speed") / 100 + r.number("speed") * MOVE + rush;
            }
            case "earth" -> melee * r.number("wound") / 100 + (r.has("spike-damage") ? r.number("spike-damage") / every(r, "spike", MELEE) : 0)
                    + (r.has("quake-damage") ? (r.number("quake-damage") + r.number("quake-root") * STOP / 2) / r.number("quake-every") : 0);
            case "frost" -> {
                double freeze = !r.has("freeze") ? 0 : r.number("freeze") * STOP * 2 / (r.number("stacks") / SHOTS + r.number("freeze") + r.number("immune")) + bow * r.number("stacks") / 2 * r.number("stack-damage") / 100 * 0.6;
                yield r.number("slow") * MOVE + TAKEN * r.number("attack-slow") / 100 + freeze;
            }
            case "poison" -> r.number("stacks") * r.number("damage") * 0.95 + r.number("heal-cut") / 100 + (r.has("burst-damage") ? r.number("burst-damage") / r.number("burst-every") : 0);
            case "blood" -> melee * r.number("steal") / 100 + (r.has("marks") ? 0.25 * r.number("burst-damage") / 4 : 0) // 혼자인 상대에게는 표식이 터지지 않으므로 낮게 봄
                    + (r.has("focus-reduce") ? 0.5 * (r.number("drain-damage") + r.number("drain-heal") + TAKEN * r.number("focus-reduce") / 100) - 0.25 : 0);
            case "light" -> SHOTS * r.number("damage") + bow * r.number("lit-damage") * (1 + r.number("far-rate")) / 2 / 100 + (r.has("blind") ? r.number("blind") / every(r, "blind", SHOTS) : 0)
                    + (r.has("pillar-damage") ? (r.number("pillar-damage") + r.number("pillar-heal")) * 0.8 / every(r, "pillar", SHOTS) : 0) + (r.has("ray-damage") ? r.number("ray-damage") / r.number("ray-every") : 0);
            case "dark" -> melee * 0.35 * r.number("ambush") / 100 + r.number("blind") / 6 // 셋 중 하나쯤 뒤에서 때린다고 봄
                    + (r.has("clones") ? r.number("clones") * r.number("clone-damage") / every(r, "clone", MELEE) : 0) + (r.has("step-range") ? 4 / r.number("step-every") : 0);
            case "gravity" -> r.number("slow") * MOVE + (r.has("pull-damage") ? r.number("pull-damage") / every(r, "pull", MELEE) : 0)
                    + (r.has("field-damage") ? (r.number("field-damage") + 1) / r.number("field-every") : 0) + (r.has("slam-damage") ? (r.number("slam-damage") + STOP / 2) / r.number("slam-every") : 0);
            case "void" -> (r.number("sever-damage") + r.number("rift-damage") * r.number("rift-time") * 0.7) / every(r, "sever", MELEE)
                    + (r.has("blink-distance") ? (r.number("sever-damage") * 0.5 + 2) / r.number("blink-every") : 0) + melee * r.number("execute-below") / 100;
            case "steel" -> {
                double cycle = r.number("stance-time") + r.number("stance-every"), stance = !r.has("stance-hits") ? 0
                        : r.number("stance-time") / cycle * TAKEN * 4 * (r.number("stance-reduce") - r.number("reduce")) / 100 + Math.min(4 * r.number("stance-max"), TAKEN * r.number("stance-time") * 0.65 * 4 * r.number("stance-return") / 100) / cycle;
                yield TAKEN * 4 * (r.number("reduce") + r.number("block")) / 100 + stance;
            }
            case "water" -> 4 * (r.number("heal") + (r.has("shield") ? r.number("shield") / every(r, "wash", HURT) : 0) + (r.has("wave-damage") ? (r.number("wave-damage") + r.number("wave-heal") + 0.1) / r.number("wave-every") : 0));
            // 영혼은 평균 8개쯤. 아래의 20은 한 번 싸우는 시간
            case "soul" -> TAKEN * 8 * 4 * r.number("soul-reduce") / 100 + r.number("kill-heal") * 4 / 20 + r.number("souls") * 4 * (r.number("burst-damage") + r.number("burst-heal")) / 20 + (r.has("revive-heal") ? 0.2 : 0);
            case "creation" -> 4 * r.number("shield") / r.number("shield-every") + (r.has("blade-damage") ? r.number("blade-damage") / r.number("blade-every") : 0) + 4 * r.number("remake-heal") / 20
                    + (r.has("realm-heal") ? r.number("realm-time") * 4 * (r.number("realm-heal") + TAKEN * r.number("realm-reduce") / 100) / r.number("realm-every") : 0);
            // ---------- 권능 ----------
            // 베인 자리에서 벗어나는 적도 있으므로 폭발은 넷 중 셋, 끌어당기면 열 중 아홉이 맞는다고 봄
            case "space" -> (r.number("cut-damage") + r.number("cut-burst") * (r.has("fold-power") ? 0.9 : 0.75)) / every(r, "cut", MELEE) + (r.has("gate-damage") ? (r.number("gate-damage") + 1) / r.number("gate-every") : 0)
                    + (r.has("distort-damage") ? (r.number("distort-damage") + r.number("distort-time") * STOP / 2) / r.number("distort-every") : 0);
            case "destruction" -> melee * r.number("shatter-percent") / 100 + (r.has("wreck-damage") ? r.number("wreck-damage") / r.number("wreck-every") : 0)
                    + (r.has("doom-damage") ? r.number("doom-damage") / r.number("doom-every") : 0) + melee * r.number("end-damage") / 2 / 100;
            case "war" -> {
                double stacks = 0; // 20초 동안 싸울 때 평균으로 쌓여 있는 전의
                for (int i = 1; i <= r.whole("war-stacks"); i++) stacks += Math.max(0, 1 - i * r.number("war-every") / FIGHT);
                double cry = !r.has("cry-heal") ? 0 : (r.number("cry-heal") + r.number("cry-time") * (r.number("cry-speed") * MOVE + TAKEN * r.number("cry-weaken") / 100)) / r.number("cry-every");
                double avatar = !r.has("avatar-time") ? 0 : Math.max(0, FIGHT - r.number("war-stacks") * r.number("war-every")) / FIGHT * (melee * 1.8 * r.number("avatar-damage") + TAKEN * r.number("avatar-reduce")) / 100;
                yield melee * stacks * r.number("war-damage") / 100 + cry + avatar + (r.has("charge-damage") ? (r.number("charge-damage") + stacks * r.number("charge-bonus")) / r.number("charge-every") : 0);
            }
            case "devour" -> {
                double enemy = stolen(r, "feed-stacks"), own = stolen(r, "feast-stacks"); // 방어력 1은 받는 피해의 약 14%
                yield r.number("feed-health") * 1.5 / r.number("feed-every") + (enemy + own) * (TAKEN * r.number("feed-attack") / 100 + TAKEN * 0.14 * r.number("feed-armor"))
                        + r.number("drain-time") * (r.number("drain-damage") + r.number("drain-heal")) / r.number("feed-every") + (r.has("maw-damage") ? r.number("maw-damage") / r.number("maw-every") : 0) + melee * own * r.number("feed-health") * r.number("gorge-damage") / 100;
            }
            case "time" -> bow * r.number("echo-percent") / 100 + (r.has("stop-time") ? r.number("stop-time") * STOP / every(r, "stop", SHOTS) : 0) + (r.has("rewind-heal") ? r.number("rewind-heal") / r.number("rewind-every") : 0)
                    + (r.has("zone-damage") ? (r.number("zone-damage") + r.number("zone-time") * (r.number("zone-slow") * MOVE + TAKEN * r.number("zone-attack") / 100)) / r.number("zone-every") : 0);
            case "chaos" -> SHOTS * (r.number("warp-damage") + 0.5) + (r.has("charm-time") ? r.number("charm-time") * STOP / every(r, "charm", SHOTS) : 0) + (r.has("swap-damage") ? (r.number("swap-damage") + 1) / r.number("swap-every") : 0)
                    + (r.has("world-damage") ? r.number("world-time") * 0.7 * (r.number("world-damage") + 0.5) / r.number("world-every") : 0);
            case "fate" -> bow * r.number("crit-chance") * r.number("crit-damage") / 10000 + TAKEN * r.number("miss") / 100 * 0.9 + (r.has("dice-damage") ? 3.5 * r.number("dice-damage") / every(r, "dice", SHOTS) : 0)
                    + (r.has("scale-win") ? (r.number("scale-chance") * (r.number("scale-win") + r.number("scale-heal")) + (100 - r.number("scale-chance")) * r.number("scale-lose")) / 100 / r.number("scale-every") : 0) + r.number("refuse-chance") / 100 * 0.4;
            // 봉인은 상대의 룬을 멈추므로 1초에 1.5로 봄
            case "order" -> TAKEN * 4 * r.number("law-reduce") * r.number("law-stacks") * 0.9 / 100 + (r.has("judge-damage") ? (4 * r.number("judge-damage") + r.number("seal") * 1.5) / every(r, "judge", HURT) : 0)
                    + (r.has("cap") ? 0.05 : 0) + (r.has("court-weaken") ? r.number("court-time") * (1.5 + TAKEN * 4 * r.number("court-weaken") / 100) / r.number("court-every") : 0);
            case "life" -> 4 * (r.number("vital") / FIGHT + r.number("seed-heal") / r.number("seed-every")) + (r.has("spirit-damage") ? 2 * 4 * r.number("spirit-damage") * r.number("spirit-time") / r.number("spirit-every") : 0)
                    + (r.has("erase") ? Math.min(r.number("erase-max"), 30 * 4 * r.number("erase") / 100) / every(r, "erase", HURT) : 0) + (r.has("tree-heal") ? r.number("tree-time") * 4 * (r.number("tree-heal") + r.number("tree-drain")) / r.number("tree-every") : 0);
            default -> throw new AssertionError(r.id());
        };
    }

    /** 늘어나는 전투력(%). 갑옷은 막은 만큼 버티는 시간이 늘어나는 것으로 셈 */
    private static double power(Rune rune) {
        double value = value(rune);
        if (rune.element().kinds().contains("armor")) return value / (TAKEN - value) * 100;
        return value / (rune.element().kinds().contains("bow") ? SHOTS * ARROW : MELEE * BLOW) * 100;
    }

    /** 같은 등급이면 비슷하게 강하고, 등급이 오르면 눈에 띄게 강해짐 */
    @Test
    void everyGradeIsWorthItsName() {
        StringBuilder table = new StringBuilder();
        boolean ok = true;
        for (Element element : book.elements()) {
            double before = 0;
            table.append(String.format("%n%-9s", element.id()));
            for (Grade grade : element.grades()) {
                double now = power(new Rune(book, element, grade)), goal = GOAL.get(grade);
                boolean fine = now >= goal * 0.8 && now <= goal * 1.25 && now >= before * 1.35;
                ok &= fine;
                table.append(String.format(" %s %.0f%%%s", grade.key(), now, fine ? "" : "(!)"));
                before = now;
            }
        }
        System.out.println(table);
        assertTrue(ok, table.toString());
    }

    /** 이어받는 값이라도 높은 등급이 낮은 등급보다 나쁜 수치는 없음 */
    @Test
    void noNumberGetsWorse() {
        for (Element element : book.elements()) for (Grade grade : element.grades()) {
            Rune now = new Rune(book, element, grade), next = now.next();
            if (next == null) continue;
            ConfigurationSection level = root.getConfigurationSection("elements." + element.id() + ".levels." + next.grade().key());
            for (String key : level.getKeys(false)) if (now.has(key) && !(level.get(key) instanceof Boolean)) {
                boolean smaller = key.endsWith("-every") || key.endsWith("-wait") || key.endsWith("-charge") || key.equals("marks") || key.equals("stance-hits") || key.equals("judge-hits");
                double from = now.number(key), to = next.number(key);
                assertTrue(smaller ? to <= from : to >= from, element.id() + ":" + next.grade().key() + " " + key + " " + from + " → " + to);
            }
        }
    }

    // ------------------------------------------------------------ 비용
    /** 마법 파편으로 바꾼 값 */
    private double shards(String item, double amount) {
        return switch (item) {
            case "magic-shard" -> amount;
            case "magic-piece" -> amount * String.join("", items.getStringList("materials.crafting.recipes.magic-piece.shape")).length();
            default -> throw new AssertionError(item);
        };
    }

    /** 그 등급으로 올릴 때까지 드는 파편의 기댓값 */
    private double cost(Grade grade, String key) {
        ConfigurationSection s = root.getConfigurationSection("upgrade.grades." + grade.key());
        return s.getMapList(key).stream().mapToDouble(raw -> shards(String.valueOf(raw.get("item")), ((Number) raw.get("amount")).doubleValue())).sum() / (s.getDouble("chance") / 100);
    }

    @Test
    void costsDoubleEachGradeAndArmorSetsCostAThirdPerPiece() {
        double before = 0;
        Map<String, String> table = new LinkedHashMap<>();
        for (Grade grade : Grade.values()) if (grade != Grade.COMMON) {
            double weapon = cost(grade, "costs"), armor = cost(grade, "costs-armor");
            table.put(grade.key(), String.format(Locale.ROOT, "%.1f / %.1f", weapon, armor));
            assertTrue(before == 0 || weapon >= before * 2 && weapon <= before * 4, table.toString());
            assertTrue(armor * 4 >= weapon * 1.2 && armor * 4 <= weapon * 1.5, table.toString());
            before = weapon;
        }
        System.out.println(table);
        assertEquals(List.of("7.5 / 2.5", "28.3 / 10.0", "80.0 / 27.5", "180.0 / 60.0", "380.0 / 133.3"), List.copyOf(table.values()));
    }

    /** 룬을 분해해 이득을 볼 수 없음: 낮은 등급을 강화해 분해하는 것보다 그대로 분해하는 편이 나음 */
    @Test
    void dismantlingNeverPaysForUpgrades() {
        ConfigurationSection s = items.getConfigurationSection("materials.dismantle.runes");
        for (String armor : List.of("", "armor.")) for (Grade grade : Grade.values()) if (grade != Grade.COMMON) {
            double low = worth(s, armor, Grade.values()[grade.ordinal() - 1]), high = worth(s, armor, grade);
            assertTrue(high > low && high < low + cost(grade, armor.isEmpty() ? "costs" : "costs-armor"), armor + grade + " " + low + " → " + high);
        }
    }

    private double worth(ConfigurationSection s, String prefix, Grade grade) {
        String path = s.contains(prefix + grade.key()) ? prefix + grade.key() : grade.key();
        return shards(s.getString(path + ".item"), s.getInt(path + ".amount"));
    }

    /** 사냥으로 1시간에 약 40개 */
    @Test
    void huntingGivesTheAssumedAmount() {
        ConfigurationSection drop = items.getConfigurationSection("materials.hunting.drops.magic-shard");
        assertEquals(40, 200 * drop.getDouble("chance") / 100 * (drop.getInt("min") + drop.getInt("max")) / 2, 3);
        assertTrue(drop.getInt("hourly-limit") <= 60);
    }
}
