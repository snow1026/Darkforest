package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoreSpecTest {
    @Test
    void configuredDefaultShowsLore() {
        LoreSpec defaults = new LoreSpec(true, null, null, null, null, null, null, null, null, null);

        assertTrue(LoreSpec.EMPTY.over(defaults).shown());
    }

    @Test
    void explicitFalseHidesLore() {
        LoreSpec hidden = new LoreSpec(false, null, null, null, null, null, null, null, null, null);

        assertFalse(hidden.shown());
    }

    @Test
    void unspecifiedShowValueDefaultsToVisible() {
        assertTrue(LoreSpec.EMPTY.shown());
    }
}