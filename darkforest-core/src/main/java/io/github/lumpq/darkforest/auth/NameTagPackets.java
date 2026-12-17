package io.github.lumpq.darkforest.auth;

import io.github.lumpq.darkforest.mappings.NameTagMapping;
import io.github.lumpq.darkforest.mappings.NameTagMappingBootstrap;
import io.github.lumpq.darkforest.mappings.NameTagMappingResolver;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/** Rewrites outgoing profile and scoreboard packets when a version mapping adapter is present. */
public final class NameTagPackets {
    private static AutoCloseable registration;

    private NameTagPackets() {}

    public static synchronized void register(Plugin plugin, AuthService auth) throws Exception {
        if (registration != null) return;
        NameTagMappingResolver resolver = new NameTagMappingResolver() {
            @Override
            public NameTagMapping byUuid(UUID uuid) {
                return mapping(auth.store().byUuid(uuid), auth.settings());
            }

            @Override
            public NameTagMapping byMinecraftName(String minecraftName) {
                return mapping(auth.store().byMinecraftName(minecraftName), auth.settings());
            }
        };
        registration = NameTagMappingBootstrap.install(plugin, resolver);
    }

    private static NameTagMapping mapping(AuthUser user, AuthSettings settings) {
        if (user == null || settings == null || !settings.enabled() || !settings.renameMinecraft()) return null;
        return new NameTagMapping(user.minecraftName(), user.userName());
    }

    public static synchronized void unregister(Plugin plugin) {
        if (registration == null) return;
        try {
            registration.close();
        } catch (Exception exception) {
            plugin.getLogger().warning("이름표 패킷 어댑터를 종료하지 못했습니다: " + exception.getMessage());
        } finally {
            registration = null;
        }
    }
}
