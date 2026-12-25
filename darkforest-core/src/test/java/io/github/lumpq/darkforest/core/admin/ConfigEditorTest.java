package io.github.lumpq.darkforest.core.admin;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfigEditorTest {
    private static final String DEFAULTS = """
            root:
              # 단계 설명
              level: 3        # 옆 설명
              chances:
                "1-5": { success: 100, down: 0 }
              times:
                - type: DAILY
                  time: "09:00:00"
              names: [a, b]     # 이름 목록
              extra: { x: 1, y: 2 }
            """;
    @TempDir Path folder;
    private ConfigEditor editor;

    @BeforeEach
    void setUp() throws Exception {
        editor = new ConfigEditor(folder, name -> new ByteArrayInputStream(DEFAULTS.getBytes(StandardCharsets.UTF_8)));
        Files.writeString(folder.resolve("a.yml"), "root:\n  # 단계 설명\n  level: 5        # 옆 설명\n  mine: 1.5\n");
    }

    private YamlConfiguration edit(java.util.function.Consumer<ConfigEditor.Doc> change) throws Exception {
        ConfigEditor.Doc doc = editor.load("a.yml");
        change.accept(doc);
        editor.save("a.yml", doc);
        return YamlConfiguration.loadConfiguration(folder.resolve("a.yml").toFile());
    }

    @Test
    void readsValuesDefaultsAndComments() throws Exception {
        ConfigEditor.Doc doc = editor.load("a.yml");
        assertEquals(5, doc.value(List.of("root", "level")));
        assertFalse(doc.isDefault(List.of("root", "level")));
        assertTrue(doc.isDefault(List.of("root", "names")));
        assertEquals(100, doc.value(List.of("root", "chances", "1-5", "success")));
        assertEquals("09:00:00", doc.value(List.of("root", "times", 0, "time")));
        assertEquals(List.of("level", "chances", "times", "names", "extra", "mine"), doc.children(List.of("root")));
        assertEquals(List.of("단계 설명", "옆 설명"), doc.comments(List.of("root", "level")));
    }

    @Test
    void changesKeepCommentsAndCompleteMissingParents() throws Exception {
        YamlConfiguration saved = edit(doc -> {
            doc.set(List.of("root", "level"), 7);
            doc.set(List.of("root", "extra", "x"), 9);
        });
        assertEquals(7, saved.getInt("root.level"));
        assertEquals(9, saved.getInt("root.extra.x"));
        assertEquals(2, saved.getInt("root.extra.y"), "같은 묶음의 나머지 기본값도 함께 적음");
        assertTrue(Files.readString(folder.resolve("a.yml")).contains("# 단계 설명"));
    }

    @Test
    void editsInsideLists() throws Exception {
        YamlConfiguration saved = edit(doc -> {
            doc.set(List.of("root", "times", 0, "time"), "10:00:00");
            doc.set(List.of("root", "times", 1), Map.of("type", "WEEKLY"));
            doc.set(List.of("root", "names", 2), "c");
            doc.remove(List.of("root", "names", 0));
        });
        assertEquals("10:00:00", saved.getMapList("root.times").get(0).get("time"));
        assertEquals("DAILY", saved.getMapList("root.times").get(0).get("type"));
        assertEquals("WEEKLY", saved.getMapList("root.times").get(1).get("type"));
        assertEquals(List.of("b", "c"), saved.getStringList("root.names"));
        assertTrue(Files.readString(folder.resolve("a.yml")).contains("# 이름 목록"), "목록 옆의 주석은 위로 옮겨 남김");
    }

    @Test
    void removingRestoresDefault() throws Exception {
        ConfigEditor.Doc doc = editor.load("a.yml");
        doc.remove(List.of("root", "level"));
        doc.remove(List.of("root", "mine"));
        assertEquals(3, doc.value(List.of("root", "level")));
        assertNull(doc.value(List.of("root", "mine")));
    }

    @Test
    void longTextSplitsAndJoinsWithoutLoss() {
        String text = "<red>죽어서 접속할 수 없습니다.\n<gray>남은 시간: <white><time>\n<gray>가문의 파일런에서 부활시킬 수 있습니다. Some english words here too.";
        List<String> parts = SignText.parts(SignText.encode(text));
        assertTrue(parts.size() > 1);
        assertEquals(text, SignText.decode(String.join("", parts)));
        for (String part : parts) assertTrue(SignText.lines(part).size() <= SignText.LINES + 1, part);
        for (String line : SignText.lines(SignText.encode(text))) assertEquals(line, line.strip());
        assertEquals("a".repeat(500), String.join("", SignText.lines("a".repeat(500))));
        assertEquals(" ".repeat(60), String.join("", SignText.lines(" ".repeat(60))));
        assertEquals(List.of(), SignText.lines(""));
    }
}
