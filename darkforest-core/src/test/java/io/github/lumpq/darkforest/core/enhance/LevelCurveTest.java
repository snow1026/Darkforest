package io.github.lumpq.darkforest.core.enhance;

import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LevelCurveTest {
    @Test
    void spreadsTotalEvenlyUpToTheItemMaximum() {
        MemoryConfiguration section = new MemoryConfiguration();
        section.set("total", 50);
        LevelCurve curve = LevelCurve.parse(section, 1);
        assertEquals(0, curve.at(0, 10));
        assertEquals(5, curve.at(1, 10));
        assertEquals(50, curve.at(10, 10));
    }

    @Test
    void levelTableOverridesTotal() {
        MemoryConfiguration section = new MemoryConfiguration();
        section.set("total", 50);
        section.set("levels.1-3", 2.0);
        section.set("levels.5", 9.0);
        LevelCurve curve = LevelCurve.parse(section, 1);
        assertEquals(2, curve.at(4, 10));
        assertEquals(9, curve.at(10, 10));
    }
}
