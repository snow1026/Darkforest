package io.github.lumpq.darkforest.mappings;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
                (PaperMappingAdapter) () -> "26.3",
                (PaperMappingAdapter) () -> "26.3"
        )));
    }

    @Test
    void rejectsBlankMinecraftVersions() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(
                List.of((PaperMappingAdapter) () -> " ")));
    }

    @Test
    void resolvesAdaptersByPlatformAndVersion() {
        PlatformMappingAdapter paper = adapter("paper", "26.4");
        PlatformMappingAdapter spigot = adapter("spigot", "26.4");
        PaperMappingRegistry registry = new PaperMappingRegistry(List.of(paper, spigot));

        assertEquals(paper, registry.resolve("paper", "26.4").orElseThrow());
        assertEquals(spigot, registry.resolve("SPIGOT", "26.4").orElseThrow());
        assertTrue(registry.resolve("folia", "26.4").isEmpty());
    }

    @Test
    void rejectsDuplicateAdaptersForOnePlatformAndVersion() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(List.of(
                adapter("folia", "26.4"),
                adapter("folia", "26.4")
        )));
    }

    private static PlatformMappingAdapter adapter(String platform, String version) {
        return new PlatformMappingAdapter() {
            @Override
            public String platform() {
                return platform;
            }

            @Override
            public String minecraftVersion() {
                return version;
            }
        };
    }
}