package io.github.lumpq.darkforest.core.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ConfigsTest {
    @Test
    void splitSectionReplacesTheBaseSectionWithoutMutatingTheSource() {
        YamlConfiguration base = new YamlConfiguration();
        base.set("gui.legacy-button", "old");

        YamlConfiguration split = new YamlConfiguration();
        split.set("gui.enabled", true);
        split.set("gui.buttons.roll", "ROLL");
        split.set("gui.source-only", "kept");

        Configs.copy(split, base, "gui");

        assertTrue(base.getBoolean("gui.enabled"));
        assertEquals("ROLL", base.getString("gui.buttons.roll"));
        assertFalse(base.contains("gui.legacy-button"));
        assertEquals("kept", split.getString("gui.source-only"));
    }

    @Test
    void movesCommentsBesideFlowValues() {
        assertEquals("a:\n  # 설명 # 둘\n  b: [1, \"#x\"]\n  c: 1 # 그대로\n", Configs.keepComments("a:\n  b: [1, \"#x\"]   # 설명 # 둘\n  c: 1 # 그대로\n"));
        String quoted = "a: \"[x] # 주석 아님\"\n";
        assertEquals(quoted, Configs.keepComments(quoted));
    }
}
