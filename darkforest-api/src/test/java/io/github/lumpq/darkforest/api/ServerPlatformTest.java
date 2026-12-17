package io.github.lumpq.darkforest.api;

import io.github.lumpq.darkforest.mappings.ServerPlatform;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerPlatformTest {
    @Test
    void detectsFoliaFromServerIdentity() {
        assertEquals(ServerPlatform.FOLIA,
                ServerPlatform.detect("Folia", "io.papermc.paper.Server", "Folia 26.4", false));
    }

    @Test
    void detectsPaperBeforeGenericSchedulerCapabilities() {
        assertEquals(ServerPlatform.PAPER,
                ServerPlatform.detect("Paper", "io.papermc.paper.Server", "Paper 26.4", true));
    }

    @Test
    void detectsSpigotAsTheFallbackPlatform() {
        assertEquals(ServerPlatform.SPIGOT,
                ServerPlatform.detect("Spigot", "org.bukkit.craftbukkit.CraftServer", "Spigot 1.21.11", false));
    }
}