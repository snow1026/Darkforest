package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordPermissionPolicyTest {
    @Test
    void administratorPermissionGrantsAdminAccess() {
        DiscordPermissionPolicy policy = new DiscordPermissionPolicy(settings(List.of(), List.of()));

        assertTrue(policy.isAdmin(member(true)));
    }

    @Test
    void configuredAdminRoleGrantsAdminAccess() {
        DiscordPermissionPolicy policy = new DiscordPermissionPolicy(settings(List.of(), List.of("admin-role")));

        assertTrue(policy.isAdmin(member(false, "admin-role")));
        assertFalse(policy.isAdmin(member(false, "other-role")));
    }

    @Test
    void registrationRequiresConfiguredRoleButAllowsEveryoneWhenUnset() {
        DiscordPermissionPolicy restricted = new DiscordPermissionPolicy(settings(List.of("register-role"), List.of()));
        DiscordPermissionPolicy unrestricted = new DiscordPermissionPolicy(settings(List.of(), List.of()));

        assertTrue(restricted.hasRegistrationRole(member(false, "register-role")));
        assertFalse(restricted.hasRegistrationRole(member(false, "other-role")));
        assertTrue(unrestricted.hasRegistrationRole(member(false)));
    }

    private static AuthSettings settings(List<String> registerRoles, List<String> adminRoles) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("auth.discord.register-role-ids", registerRoles);
        config.set("auth.discord.admin-role-ids", adminRoles);
        return AuthSettings.load(config);
    }

    private static Member member(boolean administrator, String... roleIds) {
        List<Role> roles = java.util.Arrays.stream(roleIds).map(DiscordPermissionPolicyTest::role).toList();
        return proxy(Member.class, (method, args) -> switch (method.getName()) {
            case "hasPermission" -> administrator && java.util.Arrays.stream((Permission[]) args[0])
                    .anyMatch(permission -> permission == Permission.ADMINISTRATOR);
            case "getRoles" -> roles;
            default -> defaultValue(method.getReturnType());
        });
    }

    private static Role role(String id) {
        return proxy(Role.class, (method, args) -> method.getName().equals("getId") ? id : defaultValue(method.getReturnType()));
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Invocation invocation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> type.getSimpleName() + " test proxy";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                };
            }
            return invocation.invoke(method, args == null ? new Object[0] : args);
        });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        return null;
    }

    @FunctionalInterface
    private interface Invocation {
        Object invoke(java.lang.reflect.Method method, Object[] args) throws Throwable;
    }
}