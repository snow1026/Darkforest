package io.github.lumpq.darkforest.core.family;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilySettingsTest {
    @Test
    void loadsYamlSettingsAndAppliesConfiguredDefaultsToNewFamilies() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("family.enabled", false);
        config.set("family.max-members", 24);
        config.set("family.default-prefix", "<gold>별빛</gold>");
        config.set("family.default-description", "초기 소개");
        config.set("family.default-max-members", 12);
        config.set("family.display-format", "<prefix> <name>");

        FamilySettings settings = FamilySettings.from(config);
        FamilyData family = settings.newFamily("Star", "Leader");

        assertFalse(settings.enabled());
        assertEquals(24, settings.maxMembers());
        assertEquals("<prefix> <name>", settings.displayFormat());
        assertEquals("Leader", family.leader());
        assertEquals("<gold>별빛</gold>", family.prefix());
        assertEquals("초기 소개", family.description());
        assertEquals(12, family.maxMembers());
    }

    @Test
    void missingOrInvalidNewFamilyLimitInheritsTheGlobalLimit() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("family.max-members", 18);
        config.set("family.default-max-members", -5);

        FamilySettings settings = FamilySettings.from(config);
        FamilyData family = settings.newFamily("Star", null);

        assertEquals(-1, family.maxMembers());
        assertEquals(18, settings.effectiveMaxMembers(family));
        assertTrue(settings.enabled());
    }

    @Test
    void loadsFamilyAccessNetherSkinAndDiscordSettings() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("family.require-membership", false);
        config.set("family.nether.enabled", false);
        config.set("family.skin.follow-leader", false);
        config.set("family.discord.enabled", false);
        config.set("family.discord.category-name", "team-{family}");
        config.set("family.discord.text-channel-name", "chat-{family}");
        config.set("family.discord.voice-channel-name", "voice-{family}");
        config.set("family.discord.member-joined-message", "{username} joined {family}");

        FamilySettings settings = FamilySettings.from(config);

        assertFalse(settings.requireMembership());
        assertFalse(settings.separateNether());
        assertFalse(settings.followLeaderSkin());
        assertFalse(settings.discordEnabled());
        assertEquals("team-{family}", settings.discordCategoryFormat());
        assertEquals("chat-{family}", settings.discordTextChannelFormat());
        assertEquals("voice-{family}", settings.discordVoiceChannelFormat());
        assertEquals("{username} joined {family}", settings.discordJoinMessage());
    }
}