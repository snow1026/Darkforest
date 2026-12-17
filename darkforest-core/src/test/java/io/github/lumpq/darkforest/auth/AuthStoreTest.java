package io.github.lumpq.darkforest.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void persistsDiscordIdentityAndRegistrationCount() throws IOException {
        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();
        store.save(user("First", "discord-123", "discord-user", "First Nickname"));
        store.save(user("Second", "discord-123", "discord-user", "Second Nickname"));

        AuthStore reloaded = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        reloaded.load();

        assertEquals(2, reloaded.countByDiscord("discord-123"));
        assertEquals("discord-user", reloaded.byName("First").discordName());
        assertEquals("First Nickname", reloaded.byName("First").previousNickname());
        String json = Files.readString(tempDir.resolve("info/users/First.json"));
        assertTrue(json.contains("\"discordId\": \"discord-123\""));
        assertTrue(json.contains("\"discordName\": \"discord-user\""));
        assertTrue(json.contains("\"previousNickname\": \"First Nickname\""));
    }

    @Test
    void loadsOlderRecordsWithoutDiscordFields() throws IOException {
        Path users = Files.createDirectories(tempDir.resolve("info/users"));
        Files.writeString(users.resolve("Legacy.json"), """
                {
                  "uuid": "00000000-0000-0000-0000-000000000001",
                  "minecraftName": "LegacyPlayer",
                  "userName": "Legacy",
                  "registeredAt": "2026-01-01T00:00:00Z",
                  "registeredBy": "legacy"
                }
                """);

        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();

        AuthUser legacy = store.byName("Legacy");
        assertTrue(legacy.discordId().isEmpty());
        assertTrue(legacy.discordName().isEmpty());
        assertEquals(0, store.countByDiscord("discord-123"));
    }

    private static AuthUser user(String userName, String discordId, String discordName, String nickname) {
        return new AuthUser(UUID.randomUUID().toString(), userName + "Player", userName,
                discordId, discordName, nickname, "2026-01-01T00:00:00Z", "discord:" + discordId);
    }
}