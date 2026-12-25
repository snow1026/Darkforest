package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.version.nametag.NameTagMapping;
import io.github.lumpq.darkforest.core.version.nametag.NameTagMappingResolver;
import org.bukkit.plugin.Plugin;

import java.util.UUID;

/** 등록된 이름이 보이도록 프로필과 팀 패킷을 바꿉니다. 패킷 처리는 버전 모듈이 맡습니다. */
public final class NameTagPackets {
    private AutoCloseable registration;

    public NameTagPackets() {}

    public synchronized void register(Plugin plugin, AuthService auth) throws Exception {
        if (registration != null) return;
        if (DarkforestImpl.get().bridge().nameTags() == null) return; // 이유는 VersionLoader가 알림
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
        registration = DarkforestImpl.get().bridge().nameTags().install(plugin, resolver);
        plugin.getLogger().info("Name-tag bridge ready: " + DarkforestImpl.get().bridge().id());
    }

    private static NameTagMapping mapping(AuthUser user, AuthSettings settings) {
        if (user == null || settings == null || !settings.enabled() || !settings.renameMinecraft()) return null;
        return new NameTagMapping(user.minecraftName(), user.userName());
    }

    public synchronized void unregister(Plugin plugin) {
        if (registration == null) return;
        try {
            registration.close();
        } catch (Exception exception) {
            plugin.getLogger().warning("이름표 패킷 처리를 종료하지 못했습니다: " + exception.getMessage());
        } finally {
            registration = null;
        }
    }
}
