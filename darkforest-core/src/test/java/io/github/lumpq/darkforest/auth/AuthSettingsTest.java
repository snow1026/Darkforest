package io.github.lumpq.darkforest.auth;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthSettingsTest {
    @Test
    void enforcesConfiguredLimitExceptForDiscordAdmins() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("auth.max-per-discord", 2);
        AuthSettings settings = AuthSettings.load(config);

        assertFalse(settings.discordRegistrationLimitReached(1, false));
        assertTrue(settings.discordRegistrationLimitReached(2, false));
        assertFalse(settings.discordRegistrationLimitReached(2, true));
    }

    @Test
    void zeroDisablesTheLimit() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("auth.max-per-discord", 0);
        AuthSettings settings = AuthSettings.load(config);

        assertFalse(settings.discordRegistrationLimitReached(100, false));
    }
}