package io.github.lumpq.darkforest.mappings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PaperMappingRegistryTest {
    @Test
    void resolvesOnlyAnExactMinecraftVersion() {
        PaperMappingAdapter adapter = () -> "26.3";
        PaperMappingRegistry registry = new PaperMappingRegistry(List.of(adapter));

        assertEquals(adapter, registry.resolve("26.3").orElseThrow());
        assertTrue(registry.resolve("26.2").isEmpty());
    }

    @Test
    void rejectsDuplicateAdaptersForOneMinecraftVersion() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(List.of(
                () -> "26.3",
                () -> "26.3"
        )));
    }

    @Test
    void rejectsBlankMinecraftVersions() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(List.of(() -> " ")));
    }
}