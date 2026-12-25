package io.github.lumpq.darkforest.core.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        String json = Files.readString(tempDir.resolve("info/user/" + reloaded.byName("First").uuid() + ".json"));
        assertTrue(json.contains("\"discordId\": \"discord-123\""));
        assertTrue(json.contains("\"discordName\": \"discord-user\""));
        assertTrue(json.contains("\"previousNickname\": \"First Nickname\""));
    }

    @Test
    void savesEveryScoreAndSessionAverageWithTheTargetUser() throws IOException {
        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();
        AuthUser target = user("Target", "discord-target", "target", null);
        store.save(target);
        int[] scores = {5, 4, 2, 5, 3};
        for (int i = 0; i < scores.length; i++) {
            AuthUser evaluator = user("Evaluator" + i, "discord-" + i, "evaluator" + i, null);
            store.save(evaluator);
            store.recordEvaluation(target.uniqueId(), evaluator.uniqueId(), "session-1", "attack", scores[i]);
        }

        AuthStore reloaded = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        reloaded.load();
        AuthUser saved = reloaded.byUuid(target.uniqueId());
        assertEquals(5, saved.evaluations().size());
        assertEquals(3.8, saved.evaluationAverages().get("session-1").get("attack"), 0.0001);
        assertEquals(2, saved.evaluations().get(2).scores().get("attack"));
    }

    @Test
    void rejectsSelfEvaluationAndScoresOutsideTheFivePointScale() throws IOException {
        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();
        AuthUser target = user("Target", "discord-target", "target", null);
        AuthUser evaluator = user("Evaluator", "discord-evaluator", "evaluator", null);
        store.save(target);
        store.save(evaluator);

        assertThrows(IllegalArgumentException.class, () -> store.recordEvaluation(
                target.uniqueId(), target.uniqueId(), "session-1", "health", 5));
        assertThrows(IllegalArgumentException.class, () -> store.recordEvaluation(
                target.uniqueId(), evaluator.uniqueId(), "session-1", "health", 0));
        assertThrows(IllegalArgumentException.class, () -> store.recordEvaluation(
                target.uniqueId(), evaluator.uniqueId(), "session-1", "health", 6));
        assertTrue(store.byUuid(target.uniqueId()).evaluations().isEmpty());
    }

    @Test
    void removesCancelledSessionRatingsAndRecalculatesRemainingAverages() throws IOException {
        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();
        AuthUser target = user("Target", "discord-target", "target", null);
        AuthUser evaluator = user("Evaluator", "discord-evaluator", "evaluator", null);
        store.save(target);
        store.save(evaluator);
        store.recordEvaluation(target.uniqueId(), evaluator.uniqueId(), "cancelled", "health", 1);
        store.recordEvaluation(target.uniqueId(), evaluator.uniqueId(), "completed", "health", 5);

        assertTrue(store.removeEvaluationSession("cancelled"));

        AuthUser updated = store.byUuid(target.uniqueId());
        assertEquals(1, updated.evaluations().size());
        assertEquals(5.0, updated.evaluationAverages().get("completed").get("health"), 0.0001);
        assertTrue(!updated.evaluationAverages().containsKey("cancelled"));
        assertTrue(!store.removeEvaluationSession("cancelled"));
    }

    @Test
    void uuidIndexTracksSavesAndDeletes() throws IOException {
        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();
        AuthUser original = user("Indexed", "discord-1", "user", null);
        store.save(original);
        assertEquals(original, store.byUuid(original.uniqueId()));

        AuthUser updated = new AuthUser(original.uuid(), original.minecraftName(), original.userName(),
                "discord-2", "updated", null, original.registeredAt(), original.registeredBy());
        store.save(updated);
        assertEquals(updated, store.byUuid(updated.uniqueId()));

        store.delete(updated.userName());
        assertNull(store.byUuid(updated.uniqueId()));
    }

    @Test
    void doesNotImportOrRemoveUserFilesFromTheOldDirectory() throws IOException {
        Path users = Files.createDirectories(tempDir.resolve("info/users"));
        String uuid = "00000000-0000-0000-0000-000000000001";
        Files.writeString(users.resolve("Legacy.json"), """
                {
                  "uuid": "%s",
                  "minecraftName": "LegacyPlayer",
                  "userName": "Legacy",
                  "registeredAt": "2026-01-01T00:00:00Z",
                  "registeredBy": "legacy"
                }
                """.formatted(uuid));

        AuthStore store = new AuthStore(tempDir.toFile(), Logger.getLogger("AuthStoreTest"));
        store.load();

        assertNull(store.byName("Legacy"));
        assertEquals(0, store.countByDiscord("discord-123"));
        assertTrue(Files.notExists(tempDir.resolve("info/user/" + uuid + ".json")));
        assertTrue(Files.exists(users.resolve("Legacy.json")));
    }

    private static AuthUser user(String userName, String discordId, String discordName, String nickname) {
        return new AuthUser(UUID.randomUUID().toString(), userName + "Player", userName,
                discordId, discordName, nickname, "2026-01-01T00:00:00Z", "discord:" + discordId);
    }
}