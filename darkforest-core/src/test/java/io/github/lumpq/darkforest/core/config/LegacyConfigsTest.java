package io.github.lumpq.darkforest.core.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class LegacyConfigsTest {
    @TempDir Path folder;

    private void write(String path, String text) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private YamlConfiguration read(String path) { return YamlConfiguration.loadConfiguration(folder.resolve(path).toFile()); }

    private List<String> migrate(String defaults) throws IOException {
        return new LegacyConfigs(folder, path -> new ByteArrayInputStream(defaults.getBytes(StandardCharsets.UTF_8)), Logger.getAnonymousLogger()).migrate();
    }

    @Test
    void movesValuesAndCommentsIntoBundles() throws IOException {
        write("items.yml", "custom:\n  my-stone:\n    material: STONE # 내 돌\n");
        write("costs.yml", "# 아이템은 items.yml, 소리는 feedback.yml\ndisplay:\n  free: \"무료\"\nenhance:\n  enabled: false\n");
        write("end.yml", "end-access:\n  enabled: false\nmessages:\n  prefix: \"[엔더]\"\n");
        write("world.yml", "world:\n  border:\n    size: 1234\n");
        write("enhance/attributes/armor.yml", "targets:\n  helmet:\n    total: 7\n");
        write("enhance/skills/stun.yml", "block-actions: false\n");
        write("enhance/skills/addon.yml", "mine: 1\n");
        assertEquals(List.of("world.yml", "items.yml", "abilities.yml"), migrate("extra:\n  added: 3\n"));

        assertEquals("STONE", read("items.yml").getString("custom.my-stone.material"));
        assertEquals("무료", read("items.yml").getString("costs.display.free"));
        assertFalse(read("items.yml").getBoolean("costs.enhance.enabled", true));
        assertTrue(Files.readString(folder.resolve("items.yml")).contains("# 내 돌"));
        assertTrue(Files.readString(folder.resolve("items.yml")).contains("# 아이템은 items.yml, 소리는 config.yml"));
        assertEquals(1234, read("world.yml").getInt("world.border.size"));
        assertEquals("[엔더]", read("world.yml").getString("end-messages.prefix"));
        assertEquals(3, read("world.yml").getInt("extra.added"), "예전 파일에 없던 부분은 기본값");
        assertEquals(7, read("abilities.yml").getInt("attributes.armor.targets.helmet.total"));
        assertFalse(read("abilities.yml").getBoolean("skills.stun.block-actions", true));

        assertFalse(Files.exists(folder.resolve("costs.yml")));
        assertTrue(Files.exists(folder.resolve("enhance/skills/addon.yml")), "애드온 설정은 그대로 둠");
        try (Stream<Path> files = Files.walk(folder.resolve("old-config"))) {
            assertEquals(6, files.filter(Files::isRegularFile).count());
        }
        assertEquals(List.of(), migrate(""), "두 번째에는 아무 일도 하지 않음");
    }

    @Test
    void separateFileWinsOverSameSectionInBundle() throws IOException {
        write("config.yml", "debug: true\nregistry:\n  stats:\n    armor: true\n\n  skills: {}\nenhance:\n  enabled: false\n");
        write("registry.yml", "registry:\n  stats:\n    armor: false\n");
        migrate("");
        assertFalse(read("config.yml").getBoolean("registry.stats.armor", true));
        assertTrue(read("config.yml").getBoolean("debug"));
        assertFalse(read("config.yml").getBoolean("enhance.enabled", true));
    }

    @Test
    void brokenFileFallsBackToDefaultsAndIsKept() throws IOException {
        write("auth.yml", "auth:\n  enabled: [\n");
        write("avatar.yml", "avatar:\n  enabled: false\n");
        migrate("auth:\n  enabled: true\n");
        assertTrue(read("players.yml").getBoolean("auth.enabled"));
        assertFalse(read("players.yml").getBoolean("avatar.enabled", true));
        try (Stream<Path> files = Files.walk(folder.resolve("old-config"))) {
            assertTrue(files.anyMatch(path -> path.endsWith("auth.yml")));
        }
    }

    @Test
    void newServerIsLeftAlone() throws IOException {
        write("config.yml", "debug: false\n");
        assertEquals(List.of(), migrate(""));
        assertFalse(Files.exists(folder.resolve("old-config")));
    }
}
