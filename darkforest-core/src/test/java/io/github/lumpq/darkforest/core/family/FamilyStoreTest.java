package io.github.lumpq.darkforest.core.family;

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
        store.create(new FamilyData("Keepers", null, List.of(), "", "", -1)
                .withDiscordChannels("category-id", "text-id", "voice-id"));
        store.save(store.byName("Keepers").withLeadership("Leader", List.of()).withPrefix("<blue>Keep").withMaxMembers(5));

        FamilyStore reloaded = store();
        reloaded.load();
        assertEquals("Leader", reloaded.byName("keepers").leader());
        assertEquals(5, reloaded.byName("KEEPERS").maxMembers());
        assertEquals("category-id", reloaded.byName("KEEPERS").discordCategoryId());
        assertEquals("text-id", reloaded.byName("KEEPERS").discordTextChannelId());
        assertEquals("voice-id", reloaded.byName("KEEPERS").discordVoiceChannelId());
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

    @Test
    void loadsOlderFamilyJsonWithoutDiscordChannelIds() throws IOException {
        Path directory = Files.createDirectories(tempDir.resolve("family"));
        Files.writeString(directory.resolve("Legacy.json"), """
                {"familyName":"Legacy","leader":null,"members":[],"prefix":"","description":"","maxMembers":-1}
                """);
        FamilyStore store = store();

        store.load();

        FamilyData family = store.byName("Legacy");
        assertEquals("", family.discordCategoryId());
        assertEquals("", family.discordTextChannelId());
        assertEquals("", family.discordVoiceChannelId());
    }

    private FamilyStore store() {
        return new FamilyStore(tempDir.toFile(), Logger.getLogger("FamilyStoreTest"));
    }
}