package io.github.lumpq.darkforest.api;

import io.github.lumpq.darkforest.mappings.PaperMappingRegistry;
import io.github.lumpq.darkforest.mappings.PlatformMappingAdapter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformAdapterServiceTest {
    private static final List<String> VERSIONS = List.of(
            "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4");

    @Test
    void apiArtifactContainsAllPlatformAndVersionProviders() {
        PaperMappingRegistry registry = PaperMappingRegistry.load(getClass().getClassLoader());

        for (String version : VERSIONS) {
            assertTrue(registry.resolve("paper", version).isPresent(), "Missing Paper adapter for " + version);
            assertTrue(registry.resolve("spigot", version).isPresent(), "Missing Spigot adapter for " + version);
            assertTrue(registry.resolve("folia", version).isPresent(), "Missing Folia adapter for " + version);
        }
        assertEquals(21, registry.size());
    }

    @Test
    void rejectsDuplicatePlatformAndVersionPairs() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(List.of(
                adapter("folia", "26.4"),
                adapter("FOLIA", "26.4")
        )));
    }

    @Test
    void acceptsTheSameVersionOnDifferentPlatforms() {
        PaperMappingRegistry registry = new PaperMappingRegistry(List.of(
                adapter("paper", "26.4"),
                adapter("spigot", "26.4")
        ));

        assertEquals(2, registry.size());
        assertTrue(registry.resolve("paper", "26.4").isPresent());
        assertTrue(registry.resolve("spigot", "26.4").isPresent());
    }

    @Test
    void rejectsBlankPlatformOrVersion() {
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(
                List.of(adapter(" ", "26.4"))));
        assertThrows(IllegalArgumentException.class, () -> new PaperMappingRegistry(
                List.of(adapter("paper", " "))));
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