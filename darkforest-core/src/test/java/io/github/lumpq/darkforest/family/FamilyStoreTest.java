package io.github.lumpq.darkforest.family;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void persistsAndReloadsFamilyByCaseInsensitiveName() throws IOException {
        FamilyStore store = store();
        store.load();
        store.create(new FamilyData("달빛", "Leader", List.of("Member"), "<gold>Moon", "소개", -1));

        FamilyStore reloaded = store();
        reloaded.load();

        FamilyData family = reloaded.byName("달빛");
        assertEquals("Leader", family.leader());
        assertEquals(List.of("Member"), family.members());
        assertEquals("<gold>Moon", family.prefix());
        assertEquals("소개", family.description());
        assertTrue(Files.exists(tempDir.resolve("family/달빛.json")));
        assertEquals(family, reloaded.byName("달빛"));
    }

    @Test
    void rejectsPathCharactersAndCaseInsensitiveDuplicates() throws IOException {
        FamilyStore store = store();
        store.load();
        assertThrows(IOException.class, () -> store.create(new FamilyData("../outside", null, List.of(), "", "", -1)));
        store.create(new FamilyData("Guild", null, List.of(), "", "", -1));
        assertThrows(IOException.class, () -> store.create(new FamilyData("guild", null, List.of(), "", "", -1)));
        assertFalse(Files.exists(tempDir.resolve("outside.json")));
    }

    @Test
    void updatesAndDeletesPersistedFamily() throws IOException {
        FamilyStore store = store();
        store.load();
        store.create(new FamilyData("Keepers", null, List.of(), "", "", -1));
        store.save(new FamilyData("Keepers", "Leader", List.of(), "<blue>Keep", "", 5));

        FamilyStore reloaded = store();
        reloaded.load();
        assertEquals("Leader", reloaded.byName("keepers").leader());
        assertEquals(5, reloaded.byName("KEEPERS").maxMembers());
        assertEquals("Keepers", reloaded.delete("KEEPERS").familyName());
        assertTrue(reloaded.all().isEmpty());
    }

    @Test
    void refusesMutationsWhenExistingFamilyDataIsCorrupt() throws IOException {
        Path directory = Files.createDirectories(tempDir.resolve("family"));
        Files.writeString(directory.resolve("Broken.json"), "not-json");
        FamilyStore store = store();
        store.load();

        assertThrows(IOException.class, () -> store.create(new FamilyData("New", null, List.of(), "", "", -1)));
        assertFalse(Files.exists(directory.resolve("New.json")));
    }

    private FamilyStore store() {
        return new FamilyStore(tempDir.toFile(), Logger.getLogger("FamilyStoreTest"));
    }
}