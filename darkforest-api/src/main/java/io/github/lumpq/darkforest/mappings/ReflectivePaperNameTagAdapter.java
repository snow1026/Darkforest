package io.github.lumpq.darkforest.mappings;

import io.netty.channel.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Shared transport bridge; version-specific providers control the exact server version accepted. */
public abstract class ReflectivePaperNameTagAdapter implements NameTagMappingAdapter {
    private final String platform;
    private final String minecraftVersion;

    protected ReflectivePaperNameTagAdapter(String minecraftVersion) {
        this(ServerPlatform.PAPER.id(), minecraftVersion);
    }

    protected ReflectivePaperNameTagAdapter(String platform, String minecraftVersion) {
        this.platform = platform;
        this.minecraftVersion = minecraftVersion;
    }

    @Override
    public final String platform() {
        return platform;
    }

    @Override
    public final String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public final AutoCloseable install(Plugin plugin, NameTagMappingResolver nameResolver) {
        NameTagPacketRewriter rewriter = new NameTagPacketRewriter(nameResolver);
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
        for (Player player : Bukkit.getOnlinePlayers()) {
            inject(plugin, player, rewriter, channels);
        }
        return () -> {
            HandlerList.unregisterAll(listener);
            for (UUID playerId : channels.keySet()) {
                remove(playerId, channels);
            }
        };
    }

    private static void inject(Plugin plugin, Player player, NameTagPacketRewriter rewriter, Map<UUID, Channel> channels) {
        try {
            Channel channel = channelOf(player);
            String handlerName = handlerName(plugin, player.getUniqueId());
            channel.eventLoop().execute(() -> {
                ChannelPipeline pipeline = channel.pipeline();
                if (pipeline.get(handlerName) == null && pipeline.get("packet_handler") != null) {
                    pipeline.addBefore("packet_handler", handlerName, new ChannelDuplexHandler() {
                        @Override
                        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise)
                                throws Exception {Object rewritten = rewriter.rewrite(message);
                            super.write(context, rewritten, promise);
                        }
                    });
                    channels.put(player.getUniqueId(), channel);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException exception) {
            plugin.getLogger().warning("이름표 패킷 어댑터를 플레이어 " + player.getName() + " 에 설치하지 못했습니다: " + exception.getMessage());
        }
    }

    private static Channel channelOf(Player player) throws ReflectiveOperationException {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object listener = findFieldValue(handle, "ServerGamePacketListenerImpl");
        Object connection = findFieldValue(listener, "Connection");
        for (Field field : fields(connection.getClass())) {
            if (Channel.class.isAssignableFrom(field.getType())) {
                field.setAccessible(true);
                return (Channel) field.get(connection);
            }
        }
        throw new NoSuchFieldException("Netty channel field was not found on " + connection.getClass().getName());
    }

    private static Object findFieldValue(Object target, String simpleTypeName) throws ReflectiveOperationException {
        Class<?> type = target.getClass();
        while (type != null) {
            for (Field field : fields(type)) {
                if (field.getType().getSimpleName().equals(simpleTypeName)) {
                    field.setAccessible(true);
                    Object value = field.get(target);
                    if (value != null) return value;
                }
            }
            type = type.getSuperclass();
        }
        throw new NoSuchFieldException(simpleTypeName + " field was not found on " + target.getClass().getName());
    }

    private static Field[] fields(Class<?> type) {
        return java.util.Arrays.stream(type.getDeclaredFields())
                .filter(field -> !java.lang.reflect.Modifier.isStatic(field.getModifiers()))
                .toArray(Field[]::new);
    }

    private static String handlerName(Plugin plugin, UUID playerId) {
        return plugin.getName().toLowerCase(java.util.Locale.ROOT) + "_name_tag_" + playerId.toString().replace("-", "");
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
