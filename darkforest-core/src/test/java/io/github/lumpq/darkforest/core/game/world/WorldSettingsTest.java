package io.github.lumpq.darkforest.core.game.world;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldSettingsTest {
    @Test
    void defaultsToFortyThousandBorderAndOriginCompass() {
        WorldSettings settings = WorldSettings.from(new YamlConfiguration());

        assertTrue(settings.borderEnabled());
        assertEquals(40_000, settings.borderSize());
        assertEquals(0, settings.borderCenterX());
        assertEquals(0, settings.borderCenterZ());
        assertTrue(settings.compassEnabled());
        assertEquals(0, settings.compassTargetX());
        assertEquals(0, settings.compassTargetY());
        assertEquals(0, settings.compassTargetZ());
    }

    @Test
    void readsConfiguredMapAndCompassCoordinates() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("world.border.size", 12_000);
        config.set("world.border.center-x", 100);
        config.set("world.border.center-z", -200);
        config.set("world.compass.target-x", 3);
        config.set("world.compass.target-y", 64);
        config.set("world.compass.target-z", -7);

        WorldSettings settings = WorldSettings.from(config);

        assertEquals(12_000, settings.borderSize());
        assertEquals(100, settings.borderCenterX());
        assertEquals(-200, settings.borderCenterZ());
        assertEquals(3, settings.compassTargetX());
        assertEquals(64, settings.compassTargetY());
        assertEquals(-7, settings.compassTargetZ());
    }
}