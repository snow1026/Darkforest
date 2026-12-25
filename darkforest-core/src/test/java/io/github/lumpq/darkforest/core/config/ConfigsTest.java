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
}