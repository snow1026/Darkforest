package io.github.lumpq.darkforest.core.auth;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void loadsEvaluationActivationDiscordNamesAndTemplates() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("evaluation.enabled", false);
        config.set("evaluation.discord.command", "유저평가시작");
        config.set("evaluation.discord.cancel-command", "유저평가취소");
        config.set("evaluation.discord.category-name", "심사방");
        config.set("evaluation.discord.channel-name", "심사-{username}");
        config.set("evaluation.discord.result-channel-id", "123456789012345678");
        config.set("evaluation.criteria.attack", "전투력");
        config.set("evaluation.messages.question", "{targetName} / {criterion}");
        config.set("evaluation.messages.result-score", "{criterion} 평균 {score}");
        config.set("evaluation.messages.results-completed", "평가 종료");

        EvaluationSettings settings = AuthSettings.load(config).evaluation();

        assertFalse(settings.enabled());
        assertEquals("유저평가시작", settings.commandName());
        assertEquals("유저평가취소", settings.cancelCommandName());
        assertEquals("심사방", settings.categoryName());
        assertEquals("심사-{username}", settings.channelName());
        assertEquals("123456789012345678", settings.resultChannelId());
        assertEquals("전투력", settings.criteria().get(1).name());
        assertEquals("{targetName} / {criterion}", settings.question());
        assertEquals("{criterion} 평균 {score}", settings.resultScore());
        assertEquals("평가 종료", settings.resultsCompleted());
    }
}