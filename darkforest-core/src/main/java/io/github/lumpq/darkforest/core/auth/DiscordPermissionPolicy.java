package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;

import java.util.List;

/** Shared authorization checks for Discord commands. */
final class DiscordPermissionPolicy {
    private final AuthSettings settings;

    DiscordPermissionPolicy(AuthSettings settings) {
        this.settings = settings;
    }

    boolean isAdmin(Member member) {
        return member.hasPermission(Permission.ADMINISTRATOR)
                || member.getRoles().stream().anyMatch(role -> settings.adminRoleIds().contains(role.getId()));
    }

    boolean hasRegistrationRole(Member member) {
        List<String> roleIds = settings.registerRoleIds();
        return roleIds.isEmpty() || member.getRoles().stream().anyMatch(role -> roleIds.contains(role.getId()));
    }
}
