package io.github.lumpq.darkforest.core.rules;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class RuleBookTest {
    private static final Path RESOURCES = Path.of("../darkforest-plugin/src/main/resources");
    private YamlConfiguration main;

    private static YamlConfiguration yaml(String name) { return YamlConfiguration.loadConfiguration(RESOURCES.resolve(name).toFile()); }

    @BeforeEach
    void load() {
        main = new YamlConfiguration();
        for (String file : List.of("config.yml", "world.yml", "players.yml", "team.yml", "pylon.yml", "items.yml", "runes.yml")) {
            YamlConfiguration yaml = yaml(file);
            for (String key : yaml.getKeys(true)) if (!yaml.isConfigurationSection(key)) main.set(key, yaml.get(key));
        }
    }

    private List<RuleBook.Section> build() { return new RuleBook(main, yaml("enhance.yml"), yaml("enchant.yml"), yaml("items.yml")).build(); }
    private Map<String, String> flat() { return RuleChanges.flat(build()); }

    @Test
    void defaultConfigReadsAsKoreanSentences() {
        List<RuleBook.Section> sections = build();
        if (Boolean.getBoolean("darkforest.printRules")) sections.forEach(section -> System.out.println("## " + section.title() + "\n" + section.rules().stream().map(rule -> "- " + rule.text()).collect(Collectors.joining("\n"))));
        Map<String, String> rules = RuleChanges.flat(sections);
        assertEquals(sections.stream().mapToInt(section -> section.rules().size()).sum(), rules.size(), "규칙 ID가 겹치지 않음");
        assertEquals("리더가 죽으면 1시간 동안 접속할 수 없습니다.", rules.get("death.leader"));
        assertEquals("구성원이 죽으면 1일 동안 접속할 수 없습니다.", rules.get("death.member"));
        assertTrue(rules.get("zone.own").contains("성급함 III, 저항 I, 신속 I"), rules.get("zone.own"));
        assertTrue(rules.get("items.banned").contains("겉날개, 엔더 상자"), rules.get("items.banned"));
        assertTrue(rules.get("pylon.craft").contains("유리 5개, 네더의 별 1개, 흑요석 3개"), rules.get("pylon.craft"));
        assertTrue(rules.containsKey("death.ruin") && rules.containsKey("death.wait"));
        assertTrue(rules.get("death.ruin-time").contains("1시간"), rules.get("death.ruin-time"));
        assertEquals("부서진 파일런은 아이템으로 돌아오지 않습니다.", rules.get("destroy.drop"));
        rules.values().forEach(text -> assertFalse(text.contains("<") || text.contains("null") || text.contains("  "), text));
    }

    @Test
    void switchedOffFeaturesDisappear() {
        main.set("game.ruin.enabled", false);
        main.set("pylon.features.shop", false);
        main.set("rules.hidden-sections", List.of("avatar"));
        main.set("rules.extra", List.of("욕설을 하지 마세요."));
        Map<String, String> rules = flat();
        assertFalse(rules.containsKey("death.ruin"));
        assertTrue(rules.containsKey("death.no-ruin"));
        assertFalse(rules.containsKey("features.shop"));
        assertTrue(rules.keySet().stream().noneMatch(id -> id.startsWith("avatar.")));
        assertTrue(rules.containsValue("욕설을 하지 마세요."));
        main.set("pylon.enabled", false);
        assertTrue(flat().keySet().stream().noneMatch(id -> id.startsWith("pylon.") || id.startsWith("zone.") || id.equals("death.wait")));
    }

    @Test
    void secretsNeverAppear() {
        main.set("auth.discord.token", "SECRET-TOKEN");
        main.set("auth.discord.guild-id", "123456789012345678");
        assertTrue(flat().values().stream().noneMatch(text -> text.contains("SECRET") || text.contains("123456789012345678")));
    }

    @Test
    void patchListsOnlyWhatChanged() {
        Map<String, String> before = flat();
        main.set("game.death-ban.duration.member", "12h");
        main.set("game.death-ban.kick-delay-ticks", 100); // 규칙이 아닌 값
        main.set("world.border.enabled", false);
        Map<String, List<String>> patch = RuleChanges.of(before, flat(), Map.of("death", "죽음과 부활", "world", "월드와 네더"));
        assertEquals(Set.of("죽음과 부활", "월드와 네더"), patch.keySet());
        assertEquals(List.of("🔄 구성원이 죽으면 12시간 동안 접속할 수 없습니다.\n　　이전: 구성원이 죽으면 1일 동안 접속할 수 없습니다."), patch.get("죽음과 부활"));
        assertTrue(patch.get("월드와 네더").getFirst().startsWith("➖"));
        assertTrue(RuleChanges.of(before, before, Map.of()).isEmpty());
    }

    @Test
    void detailedValuesSkipTexts() {
        YamlConfiguration enchant = yaml("enchant.yml");
        Map<String, String> before = new java.util.LinkedHashMap<>();
        RuleChanges.details(before, "랜덤 인챈트", enchant, "count", "enchants", "lock");
        enchant.set("count.max", 10);
        Map<String, String> after = new java.util.LinkedHashMap<>();
        RuleChanges.details(after, "랜덤 인챈트", enchant, "count", "enchants", "lock");
        assertEquals(List.of("🔄 랜덤 인챈트 › 슬롯 › 최대: 8 → 10"), RuleChanges.details(before, after));
    }
}
