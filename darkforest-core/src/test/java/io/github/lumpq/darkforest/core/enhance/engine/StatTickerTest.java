package io.github.lumpq.darkforest.core.enhance.engine;

import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatTickerTest {
    @Test
    void staleModifierCleanupOnlyMatchesEnhanceKeysFromThisPlugin() {
        assertTrue(StatTicker.isManagedModifier(NamespacedKey.fromString("darkforest:enhance_health_pct"), "darkforest"));
        assertFalse(StatTicker.isManagedModifier(NamespacedKey.fromString("other:enhance_health_pct"), "darkforest"));
        assertFalse(StatTicker.isManagedModifier(NamespacedKey.fromString("darkforest:other_modifier"), "darkforest"));
    }
}