package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordCommandRouterTest {
    @Test
    void familySlashCommandIncludesManagementAndSettingsSubcommands() {
        DiscordCommandRouter router = new DiscordCommandRouter(null, settings(), task -> {}, member -> true);

        SlashCommandData command = router.familyCommand();

        assertEquals("family", command.getName());
        assertEquals(Set.of("create", "create-empty", "create-for-leader", "remove", "member", "leader",
                        "kick", "list", "info", "prefix", "description", "max-members", "settings"),
                command.getSubcommands().stream().map(SubcommandData::getName).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void createSlashSubcommandHasRequiredFamilyAndOptionalLeader() {
        DiscordCommandRouter router = new DiscordCommandRouter(null, settings(), task -> {}, member -> true);

        SubcommandData create = router.familyCommand().getSubcommands().stream()
                .filter(subcommand -> subcommand.getName().equals("create"))
                .findFirst()
                .orElseThrow();
        Map<String, Boolean> required = create.getOptions().stream()
                .collect(java.util.stream.Collectors.toMap(option -> option.getName(), option -> option.isRequired()));

        assertEquals(Map.of("familyname", true, "leadername", false), required);
        assertFalse(router.familyCommand().getSubcommands().stream()
                .filter(subcommand -> subcommand.getName().equals("create-empty"))
                .findFirst().orElseThrow().getOptions().isEmpty());
        assertTrue(router.familyCommand().getSubcommands().stream()
                .filter(subcommand -> subcommand.getName().equals("list"))
                .findFirst().orElseThrow().getOptions().isEmpty());
    }

    private static AuthSettings settings() {
        return AuthSettings.load(new YamlConfiguration());
    }
}