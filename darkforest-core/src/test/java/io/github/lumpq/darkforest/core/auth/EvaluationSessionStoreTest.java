package io.github.lumpq.darkforest.core.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvaluationSessionStoreTest {
    @TempDir
    Path directory;

    @Test
    void roundTripsProgressAndSettingsAndClearsCompletedSession() throws Exception {
        EvaluationSessionStore store = store();
        EvaluationSessionStore.Snapshot snapshot = snapshot();

        store.save(snapshot);
        EvaluationSessionStore.Snapshot loaded = store.load();

        assertEquals(snapshot.id, loaded.id);
        assertEquals("FINALIZING", loaded.status);
        assertEquals("category-1", loaded.categoryId);
        assertEquals(1, loaded.resultIndex);
        assertEquals("공격력", loaded.settings.toSettings().criteria().get(1).name());
        assertEquals("123", loaded.participants.get(0).channelId);
        assertEquals(2, loaded.participants.get(0).targetIndex);
        assertTrue(loaded.participants.get(0).introductionSent);

        store.clear();

        assertFalse(Files.exists(store.file()));
        assertNull(store.load());
    }

    @Test
    void malformedSessionIsRejectedWithoutReplacingTheFile() throws Exception {
        EvaluationSessionStore store = store();
        Files.createDirectories(store.file().getParent());
        Files.writeString(store.file(), "{not-json");

        assertThrows(IOException.class, store::load);
        assertEquals("{not-json", Files.readString(store.file()));
    }

    private EvaluationSessionStore store() {
        return new EvaluationSessionStore(directory);
    }

    private static EvaluationSessionStore.Snapshot snapshot() {
        EvaluationSessionStore.Snapshot snapshot = new EvaluationSessionStore.Snapshot();
        snapshot.id = "0123456789abcdef0123456789abcdef";
        snapshot.status = "FINALIZING";
        snapshot.categoryId = "category-1";
        snapshot.resultChannelId = "result-1";
        snapshot.resultIndex = 1;
        snapshot.settings = EvaluationSessionStore.SettingsSnapshot.from(AuthSettings.load(
                new org.bukkit.configuration.file.YamlConfiguration()).evaluation());
        snapshot.registeredUserUuids = List.of("00000000-0000-0000-0000-000000000001");
        EvaluationSessionStore.ParticipantSnapshot participant = new EvaluationSessionStore.ParticipantSnapshot();
        participant.index = 0;
        participant.reviewerUuid = "00000000-0000-0000-0000-000000000001";
        participant.channelId = "123";
        participant.targetUuids = List.of("00000000-0000-0000-0000-000000000002",
                "00000000-0000-0000-0000-000000000003", "00000000-0000-0000-0000-000000000004");
        participant.targetIndex = 2;
        participant.criterionIndex = 1;
        participant.introductionSent = true;
        snapshot.participants = List.of(participant);
        return snapshot;
    }
}