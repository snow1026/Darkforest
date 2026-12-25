package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/** 관리자만 보는 알림 채널. 없으면 auth.discord.admin-role-ids 의 역할만 볼 수 있게 만듭니다. */
final class DiscordAdminChannel {
    private final List<String> adminRoles;
    private CompletableFuture<GuildMessageChannel> creating;

    DiscordAdminChannel(List<String> adminRoles) {
        this.adminRoles = adminRoles;
    }

    CompletableFuture<Void> send(Guild guild, FileConfiguration config, String message) {
        return channel(guild, config).thenCompose(channel -> channel.sendMessage(message).setAllowedMentions(List.<Message.MentionType>of()).submit()).thenApply(sent -> null);
    }

    private synchronized CompletableFuture<GuildMessageChannel> channel(Guild guild, FileConfiguration config) {
        String id = config.getString("admin.discord.channel-id", "").trim();
        if (!id.isEmpty()) {
            GuildMessageChannel found = id.matches("\\d+") ? guild.getChannelById(GuildMessageChannel.class, id) : null;
            return found != null ? CompletableFuture.completedFuture(found) : CompletableFuture.failedFuture(new IllegalStateException("config.yml 의 admin.discord.channel-id 에 적은 채널을 찾을 수 없습니다."));
        }
        String name = config.getString("admin.discord.channel-name", "관리자-알림").trim();
        // 이름만 같은 공개 채널에 기록을 흘리지 않도록 모두가 볼 수 있는 채널은 쓰지 않음
        for (var named : guild.getTextChannelsByName(name, true)) if (!guild.getPublicRole().hasPermission(named, Permission.VIEW_CHANNEL)) return CompletableFuture.completedFuture(named);
        if (!guild.getTextChannelsByName(name, true).isEmpty()) return CompletableFuture.failedFuture(new IllegalStateException("'" + name + "' 채널을 모두가 볼 수 있어 보내지 않았습니다. 비공개로 바꾸거나 admin.discord.channel-id 를 지정하세요."));
        if (!config.getBoolean("admin.discord.create-channel", true)) return CompletableFuture.failedFuture(new IllegalStateException("'" + name + "' 채널이 없습니다."));
        if (creating != null && !creating.isCompletedExceptionally()) return creating;
        creating = CompletableFuture.completedFuture(guild).thenCompose(target -> {
            var action = target.createTextChannel(name)
                    .addPermissionOverride(target.getPublicRole(), EnumSet.noneOf(Permission.class), EnumSet.of(Permission.VIEW_CHANNEL))
                    .addPermissionOverride(target.getSelfMember(), EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY), EnumSet.noneOf(Permission.class));
            for (String roleId : adminRoles) {
                Role role = roleId.matches("\\d+") ? target.getRoleById(roleId) : null;
                if (role != null) action = action.addPermissionOverride(role, EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_HISTORY), EnumSet.noneOf(Permission.class));
            }
            return action.submit().thenApply(Function.identity());
        });
        return creating;
    }
}
