package io.github.lumpq.darkforest.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigMigratorTest {
    @Test
    void migrationAddsMissingDefaultsAndPreservesExplicitValues() throws Exception {
        YamlConfiguration current = new YamlConfiguration();
        current.loadFromString("config-version: 2\nlogging:\n  enhance-results: true\ncustom:\n  keep: value\n");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString("config-version: 3\nlogging:\n  enhance-results: false\n  max-size-mb: 10\n  max-files: 5\nnew-section:\n  enabled: true\n");

        ConfigMigrator.Result result = ConfigMigrator.migrate(current, defaults, 3);

        assertTrue(result.changed());
        assertEquals(2, result.previousVersion());
        assertEquals(3, result.currentVersion());
        assertEquals(3, current.getInt("config-version"));
        assertTrue(current.getBoolean("logging.enhance-results"));
        assertEquals(10, current.getInt("logging.max-size-mb"));
        assertEquals(5, current.getInt("logging.max-files"));
        assertTrue(current.getBoolean("new-section.enabled"));
        assertEquals("value", current.getString("custom.keep"));
    }

    @Test
    void newerConfigVersionIsNotDowngradedOrModified() throws Exception {
        YamlConfiguration current = new YamlConfiguration();
        current.loadFromString("config-version: 4\ncustom: keep\n");
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.loadFromString("config-version: 3\nnew-key: value\n");

        ConfigMigrator.Result result = ConfigMigrator.migrate(current, defaults, 3);

        assertFalse(result.changed());
        assertEquals(4, current.getInt("config-version"));
        assertEquals(3, result.currentVersion());
        assertFalse(current.contains("new-key"));
        assertEquals("keep", current.getString("custom"));
    }
}