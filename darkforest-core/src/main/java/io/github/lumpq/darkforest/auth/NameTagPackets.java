package io.github.lumpq.darkforest.auth;

import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.UUID;

/** Rewrites outgoing profile and scoreboard packets when a version mapping adapter is present. */
public final class NameTagPackets {
    private static AutoCloseable registration;

    private NameTagPackets() {}

    public static synchronized void register(Plugin plugin, AuthService auth) throws Exception {
        if (registration != null) return;
        ClassLoader loader = plugin.getClass().getClassLoader();
        Class<?> resolverType = Class.forName("io.github.lumpq.darkforest.mappings.NameTagMappingResolver", true, loader);
        Object resolver = Proxy.newProxyInstance(loader, new Class<?>[]{resolverType}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "DarkforestNameTagResolver";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            AuthUser user = switch (method.getName()) {
                case "byUuid" -> auth.store().byUuid((UUID) args[0]);
                case "byMinecraftName" -> auth.store().byMinecraftName((String) args[0]);
                default -> null;
            };
            return mapping(loader, user, auth.settings());
        });
        Class<?> bootstrapType = Class.forName("io.github.lumpq.darkforest.mappings.NameTagMappingBootstrap", true, loader);
        Method install = bootstrapType.getMethod("install", Plugin.class, resolverType);
        registration = (AutoCloseable) install.invoke(null, plugin, resolver);
    }

    private static Object mapping(ClassLoader loader, AuthUser user, AuthSettings settings) throws Exception {
        if (user == null || settings == null || !settings.enabled() || !settings.renameMinecraft()) return null;
        Class<?> mappingType = Class.forName("io.github.lumpq.darkforest.mappings.NameTagMapping", true, loader);
        Constructor<?> constructor = mappingType.getConstructor(String.class, String.class);
        return constructor.newInstance(user.minecraftName(), user.userName());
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
