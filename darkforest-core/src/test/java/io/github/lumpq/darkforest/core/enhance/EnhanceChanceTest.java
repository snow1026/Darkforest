package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.enhance.EnhanceChance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnhanceChanceTest {
    @Test
    void normalizesAddonChanceValuesToValidPercentages() {
        EnhanceChance chance = EnhanceGui.enhanceChance(
                new EnhanceChance(-10, 80, 40, 120, Double.NaN));

        assertEquals(0, chance.success());
        assertEquals(100, chance.down() + chance.destroy(), 1e-9);
        assertEquals(100, chance.downOnFail());
        assertEquals(0, chance.destroyOnFail());
    }
}