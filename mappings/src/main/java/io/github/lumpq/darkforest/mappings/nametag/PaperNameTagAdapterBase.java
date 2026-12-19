package io.github.lumpq.darkforest.mappings.nametag;

import io.github.lumpq.darkforest.nametag.NameTagMappingResolver;
import io.github.lumpq.darkforest.nametag.adapter.NameTagAdapter;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public abstract class PaperNameTagAdapterBase implements NameTagAdapter {
    private final String minecraftVersion;

    protected PaperNameTagAdapterBase(String minecraftVersion) {
        this.minecraftVersion = minecraftVersion;
    }

    @Override
    public final String minecraftVersion() {
        return minecraftVersion;
    }

    protected abstract boolean isPlayerInfoPacket(Object packet);

    protected abstract boolean isTeamPacket(Object packet);

    protected abstract Channel channelOf(Player player);

    @Override
    public final AutoCloseable install(Plugin plugin, NameTagMappingResolver resolver) {
        NameTagPacketRewriter rewriter = new NameTagPacketRewriter(resolver);
        Map<UUID, Channel> channels = new ConcurrentHashMap<>();
        Listener listener = new Listener() {
            @EventHandler
            public void onJoin(PlayerJoinEvent event) {
                inject(plugin, event.getPlayer(), rewriter, channels);
            }

            @EventHandler
            public void onQuit(PlayerQuitEvent event) {
                remove(event.getPlayer().getUniqueId(), channels);
            }
        };
        Bukkit.getPluginManager().registerEvents(listener, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) inject(plugin, player, rewriter, channels);
        return () -> {
            HandlerList.unregisterAll(listener);
            for (UUID playerId : channels.keySet()) remove(playerId, channels);
        };
    }

    private void inject(Plugin plugin, Player player, NameTagPacketRewriter rewriter, Map<UUID, Channel> channels) {
        try {
            Channel channel = channelOf(player);
            String name = handlerName(plugin, player.getUniqueId());
            channel.eventLoop().execute(() -> {
                ChannelPipeline pipeline = channel.pipeline();
                if (pipeline.get(name) == null && pipeline.get("packet_handler") != null) {
                    pipeline.addBefore("packet_handler", name, new ChannelDuplexHandler() {
                        @Override
                        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                                throws Exception {
                            Object rewritten = rewriter.rewrite(message,
                                    isPlayerInfoPacket(message), isTeamPacket(message));
                            super.write(context, rewritten, promise);
                        }
                    });
                    channels.put(player.getUniqueId(), channel);
                }
            });
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("이름표 패킷 어댑터를 플레이어 " + player.getName()
                    + " 에 설치하지 못했습니다: " + exception.getMessage());
        }
    }

    private static String handlerName(Plugin plugin, UUID playerId) {
        return plugin.getName().toLowerCase(Locale.ROOT) + "_name_tag_" + playerId.toString().replace("-", "");
    }

    private static void remove(UUID playerId, Map<UUID, Channel> channels) {
        Channel channel = channels.remove(playerId);
        if (channel == null) return;
        String suffix = playerId.toString().replace("-", "");
        channel.eventLoop().execute(() -> {
            for (String name : channel.pipeline().names()) {
                if (name.endsWith("_name_tag_" + suffix)) {
                    if (channel.pipeline().context(name) != null) channel.pipeline().remove(name);
                    break;
                }
            }
        });
    }
}
