package io.github.lumpq.darkforest.mappings.v26_1;

import io.github.lumpq.darkforest.mappings.nametag.PaperNameTagAdapterBase;
import io.netty.channel.Channel;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

public final class PaperNameTagAdapter extends PaperNameTagAdapterBase {
    public PaperNameTagAdapter() { super("26.1.1"); }

    @Override
    protected boolean isPlayerInfoPacket(Object packet) { return packet instanceof ClientboundPlayerInfoUpdatePacket; }

    @Override
    protected boolean isTeamPacket(Object packet) { return packet instanceof ClientboundSetPlayerTeamPacket; }

    @Override
    protected Channel channelOf(Player player) {
        return ((CraftPlayer) player).getHandle().connection.connection.channel;
    }
}
