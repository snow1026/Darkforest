package io.github.lumpq.darkforest.platform.paper;

import io.github.lumpq.darkforest.core.version.nametag.NameTagMapping;
import io.github.lumpq.darkforest.core.version.nametag.NameTagMappingResolver;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class NameTagPacketRewriterTest {
    private static final UUID PLAYER_ID = UUID.randomUUID();

    @Test
    void rewritesProfileOnPacketCopyAndPreservesProperties() {
        GameProfile profile = new GameProfile(PLAYER_ID, "MinecraftName", Map.of("textures", "skin-data"));
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER), List.of(new Entry(profile, 42)));

        ClientboundPlayerInfoUpdatePacket rewritten = (ClientboundPlayerInfoUpdatePacket)
                rewriter().rewrite(packet, true, false);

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

        ClientboundSetPlayerTeamPacket rewritten = (ClientboundSetPlayerTeamPacket)
                rewriter().rewrite(packet, false, true);

        assertNotSame(packet, rewritten);
        assertEquals(List.of("한국이름", "Other"), rewritten.getPlayers());
        assertEquals(List.of("MinecraftName", "Other"), packet.getPlayers());
        assertEquals(packet.parameters, rewritten.parameters);
        assertEquals(packet.method, rewritten.method);
    }

    @Test
    void ignoresNamesOutsideTheProtocolLengthLimit() {
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(Action.ADD_PLAYER), List.of(new Entry(new GameProfile(PLAYER_ID, "MinecraftName", Map.of()), 1)));
        NameTagPacketRewriter rewriter = new NameTagPacketRewriter(new NameTagMappingResolver() {
            @Override public NameTagMapping byUuid(UUID uuid) {
                return new NameTagMapping("MinecraftName", "this-name-is-too-long");
            }
            @Override public NameTagMapping byMinecraftName(String name) { return null; }
        }, error -> fail(error));
        assertSame(packet, rewriter.rewrite(packet, false, false));
    }

    private static NameTagPacketRewriter rewriter() {
        return new NameTagPacketRewriter(new NameTagMappingResolver() {
            @Override public NameTagMapping byUuid(UUID uuid) {
                return PLAYER_ID.equals(uuid) ? new NameTagMapping("MinecraftName", "한국이름") : null;
            }
            @Override public NameTagMapping byMinecraftName(String name) {
                return "MinecraftName".equalsIgnoreCase(name)
                        ? new NameTagMapping("MinecraftName", "한국이름") : null;
            }
        }, error -> fail(error));
    }

    private enum Action { ADD_PLAYER, UPDATE_DISPLAY_NAME }
    private record Entry(GameProfile profile, int latency) {}

    private static final class ClientboundPlayerInfoUpdatePacket {
        private final EnumSet<Action> actions;
        private final List<Entry> entries;

        /** 실제 패킷처럼 플레이어 목록을 받는 생성자가 먼저 있음 */
        private ClientboundPlayerInfoUpdatePacket(EnumSet<Action> actions, Collection<String> players) {
            throw new ClassCastException("Entry를 ServerPlayer로 바꿀 수 없음");
        }

        private ClientboundPlayerInfoUpdatePacket(EnumSet<Action> actions, List<Entry> entries) {
            this.actions = actions;
            this.entries = List.copyOf(entries);
        }

        public EnumSet<Action> actions() { return actions; }
        public List<Entry> entries() { return entries; }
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

        public String getName() { return name; }
        public Collection<String> getPlayers() { return players; }
    }

    private record GameProfile(UUID id, String name, Map<String, String> properties) {}
}