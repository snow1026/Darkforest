package io.github.lumpq.darkforest.platform.spigot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyMiniTest {
    @Test
    void convertsColorsDecorationsAndHex() {
        assertEquals("<reset><reset><aqua>강화석", LegacyMini.convert("§r§b강화석"));
        assertEquals("<reset><red><b>A", LegacyMini.convert("§c§lA"));
        assertEquals("<reset><#7fE0a1>B", LegacyMini.convert("§x§7§f§E§0§a§1B"));
    }

    @Test
    void keepsPlainTextAndEscapesTags() {
        assertEquals("R&B 100% \\<red>", LegacyMini.convert("R&B 100% <red>"));
        assertEquals("끝§", LegacyMini.convert("끝§"));
        assertEquals("짧은 색", LegacyMini.convert("§x짧은 색"));
    }
}
