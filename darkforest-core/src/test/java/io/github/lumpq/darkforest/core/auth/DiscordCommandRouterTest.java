package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DiscordCommandRouterTest {
    @Test
    void commandsAreKoreanByDefault() {
        DiscordCommandRouter router = router(null);

        assertEquals("가문", router.familyCommand().getName());
        assertEquals(Set.of("생성", "삭제", "합병", "멤버", "리더", "추방", "목록", "정보", "접두사", "소개", "최대인원"),
                router.familyCommand().getSubcommands().stream().map(SubcommandData::getName).collect(Collectors.toSet()));
        assertEquals(Map.of("가문이름", true, "상대가문", true, "우선순위", false), options(router, "합병"));
        assertEquals(Map.of("가문이름", true, "리더", false), options(router, "생성"));
        assertTrue(options(router, "목록").isEmpty());
    }

    @Test
    void namesComeFromConfigAndInvalidOnesFallBack() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("root", "길드");
        config.set("merge", "흡수");
        config.set("list", "잘못된 이름");
        DiscordCommandRouter router = router(config);

        assertEquals("길드", router.root());
        assertFalse(options(router, "흡수").isEmpty());
        assertNotNull(options(router, "목록"));
    }

    private static Map<String, Boolean> options(DiscordCommandRouter router, String name) {
        return router.familyCommand().getSubcommands().stream().filter(sub -> sub.getName().equals(name)).findFirst().orElseThrow()
                .getOptions().stream().collect(Collectors.toMap(option -> option.getName(), option -> option.isRequired()));
    }

    private static DiscordCommandRouter router(YamlConfiguration commands) {
        return new DiscordCommandRouter(null, AuthSettings.load(new YamlConfiguration()), commands, task -> {}, member -> true);
    }
}
