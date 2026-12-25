package io.github.lumpq.darkforest.nms.v1_21_10.nametag;

import io.github.lumpq.darkforest.platform.paper.PaperNameTagBridge;
import io.netty.channel.Channel;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

public final class NameTagPackets extends PaperNameTagBridge {
    @Override
    protected boolean isPlayerInfoPacket(Object packet) { return packet instanceof ClientboundPlayerInfoUpdatePacket; }

    @Override
    protected boolean isTeamPacket(Object packet) { return packet instanceof ClientboundSetPlayerTeamPacket; }

    @Override
    protected Channel channelOf(Player player) {
        return ((CraftPlayer) player).getHandle().connection.connection.channel;
    }
}
