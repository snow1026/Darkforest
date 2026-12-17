package io.github.lumpq.darkforest.mappings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NameTagPacketRewriterTest {
    private static final UUID PLAYER_ID = UUID.randomUUID();

    @Test
    void rewritesProfileOnPacketCopyAndPreservesProperties() {
        GameProfile profile = new GameProfile(PLAYER_ID, "MinecraftName");
        profile.properties().put("textures", "skin-data");
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER), List.of(new Entry(profile, 42)));
        NameTagPacketRewriter rewriter = rewriter();

        ClientboundPlayerInfoUpdatePacket rewritten = (ClientboundPlayerInfoUpdatePacket) rewriter.rewrite(packet);

        assertNotSame(packet, rewritten);
        assertEquals("MinecraftName", packet.entries().getFirst().profile().name());
        assertEquals("한국이름", rewritten.entries().getFirst().profile().name());
        assertEquals(profile.properties(), rewritten.entries().getFirst().profile().properties());
        assertEquals(42, rewritten.entries().getFirst().latency());
    }

    @Test
    void rewritesScoreboardTeamMembersUsingTheMinecraftName() {
        ClientboundSetPlayerTeamPacket packet = new ClientboundSetPlayerTeamPacket(
                "darkforest", 4, Optional.of("parameters"), List.of("MinecraftName", "Other"));

        ClientboundSetPlayerTeamPacket rewritten = (ClientboundSetPlayerTeamPacket) rewriter().rewrite(packet);

        assertNotSame(packet, rewritten);
        assertEquals(List.of("한국이름", "Other"), rewritten.getPlayers());
        assertEquals(List.of("MinecraftName", "Other"), packet.getPlayers());
        assertEquals(packet.parameters, rewritten.parameters);
        assertEquals(packet.method, rewritten.method);
    }

    @Test
    void ignoresNamesOutsideTheProtocolLengthLimit() {
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER), List.of(new Entry(new GameProfile(PLAYER_ID, "MinecraftName"), 1)));
        NameTagPacketRewriter rewriter = new NameTagPacketRewriter(new NameTagMappingResolver() {
            @Override
            public NameTagMapping byUuid(UUID uuid) {
                return new NameTagMapping("MinecraftName", "this-name-is-too-long");
            }

            @Override
            public NameTagMapping byMinecraftName(String minecraftName) {
                return null;
            }
        });

        assertSame(packet, rewriter.rewrite(packet));
    }

    private static NameTagPacketRewriter rewriter() {
        return new NameTagPacketRewriter(new NameTagMappingResolver() {
            @Override
            public NameTagMapping byUuid(UUID uuid) {
                return PLAYER_ID.equals(uuid) ? new NameTagMapping("MinecraftName", "한국이름") : null;
            }

            @Override
            public NameTagMapping byMinecraftName(String minecraftName) {
                return "MinecraftName".equalsIgnoreCase(minecraftName)
                        ? new NameTagMapping("MinecraftName", "한국이름")
                        : null;
            }
        });
    }

    private enum Action { ADD_PLAYER, UPDATE_DISPLAY_NAME }

    private record Entry(GameProfile profile, int latency) {}

    private static final class ClientboundPlayerInfoUpdatePacket {
        private final EnumSet<Action> actions;
        private final List<Entry> entries;

        private ClientboundPlayerInfoUpdatePacket(EnumSet<Action> actions, Collection<Entry> entries) {
            this.actions = actions;
            this.entries = List.copyOf(entries);
        }

        public EnumSet<Action> actions() {
            return actions;
        }

        public List<Entry> entries() {
            return entries;
        }
    }

    private static final class ClientboundSetPlayerTeamPacket {
        private final int method;
        private final String name;
        private final Collection<String> players;
        private final Optional<String> parameters;

        private ClientboundSetPlayerTeamPacket(String name, int method, Optional<String> parameters,
                                               Collection<String> players) {
            this.method = method;
            this.name = name;
            this.parameters = parameters;
            this.players = List.copyOf(players);
        }

        public String getName() {
            return name;
        }

        public Collection<String> getPlayers() {
            return players;
        }
    }

    private static final class GameProfile {
        private final UUID id;
        private final String name;
        private final Map<String, String> properties = new java.util.HashMap<>();

        private GameProfile(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        public UUID id() {
            return id;
        }

        public String name() {
            return name;
        }

        public Map<String, String> properties() {
            return properties;
        }
    }
}