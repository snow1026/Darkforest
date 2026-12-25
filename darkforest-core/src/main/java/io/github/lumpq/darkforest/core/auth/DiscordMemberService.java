package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import org.bukkit.plugin.java.JavaPlugin;

import java.awt.Color;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Applies and restores Discord member state for authentication registrations. */
final class DiscordMemberService {
    private final JavaPlugin plugin;
    private final AuthService auth;
    private final AuthSettings settings;
    private final Supplier<Guild> guildSupplier;

    DiscordMemberService(DarkforestImpl darkforest, AuthService auth, AuthSettings settings, Supplier<Guild> guildSupplier) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.settings = settings;
        this.guildSupplier = guildSupplier;
    }

    /** Registration-time member changes; called from an asynchronous task. */
    String applyMember(AuthUser user) {
        Guild guild = guildSupplier.get();
        if (guild == null || user.discordId().isEmpty()) return null;
        List<String> warnings = new ArrayList<>();
        try {
            var member = guild.retrieveMemberById(user.discordId()).complete();
            if (settings.renameDiscord()) {
                try {
                    member.modifyNickname(user.userName()).complete();
                } catch (Exception e) {
                    warnings.add(settings.message("nickname-failed"));
                    plugin.getLogger().warning("디스코드 닉네임 변경 실패: " + e.getMessage());
                }
            }
            Role role = registeredRole(guild);
            if (role != null) {
                try {
                    guild.addRoleToMember(member, role).complete();
                } catch (Exception e) {
                    warnings.add(settings.message("role-failed"));
                    plugin.getLogger().warning("디스코드 역할 지급 실패: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("디스코드 멤버 조회 실패: " + e.getMessage());
        }
        return warnings.isEmpty() ? null : String.join("\n", warnings);
    }

    /** Restores the previous nickname and role after the user's final registration is removed. */
    void restoreMember(AuthUser user) {
        Guild guild = guildSupplier.get();
        if (guild == null || user.discordId().isEmpty()) return;
        // 같은 사람이 다른 아바타를 더 가지고 있으면 그대로 둠
        if (auth.store().countByDiscord(user.discordId()) > 0) return;
        guild.retrieveMemberById(user.discordId()).queue(member -> {
            try {
                if (settings.renameDiscord()) {
                    member.modifyNickname(user.previousNickname()).queue(null,
                            e -> plugin.getLogger().warning("닉네임 복구 실패: " + e.getMessage()));
                }
                Role role = registeredRole(guild);
                if (role != null) {
                    guild.removeRoleFromMember(UserSnowflake.fromId(user.discordId()), role).queue(null,
                            e -> plugin.getLogger().warning("역할 회수 실패: " + e.getMessage()));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("디스코드 복구 실패: " + e.getMessage());
            }
        }, error -> plugin.getLogger().warning("디스코드 멤버 조회 실패: " + error.getMessage()));
    }

    /** Publishes the registration details and Minecraft avatar. */
    void announce(AuthUser user, MessageChannel fallback) {
        Guild guild = guildSupplier.get();
        if (guild == null) return;
        MessageChannel channel = fallback;
        if (!settings.logChannelId().isEmpty()) {
            GuildMessageChannel log = guild.getChannelById(GuildMessageChannel.class, settings.logChannelId());
            if (log != null) channel = log;
            else plugin.getLogger().warning("log-channel-id 채널을 찾을 수 없습니다.");
        }
        if (channel == null) return;
        try {
            EmbedBuilder embed = new EmbedBuilder()
                    .setTitle(AuthService.fill(settings.message("embed-title"), user))
                    .setColor(new Color(0x57F287))
                    .setThumbnail(AuthService.fill(settings.faceUrl(), user))
                    .addField("userName", user.userName().replace("_", "\\_"), true)
                    .addField("마인크래프트", user.minecraftName().replace("_", "\\_"), true)
                    .addField("디스코드", user.discordId().isEmpty() ? "관리자 등록" : "<@" + user.discordId() + ">", true)
                    .addField("UUID", user.uuid(), false)
                    .setTimestamp(OffsetDateTime.parse(user.registeredAt()));
            MessageEmbed built = embed.build();
            channel.sendMessageEmbeds(built).queue(null,
                    e -> plugin.getLogger().warning("등록 알림 전송 실패: " + e.getMessage()));
        } catch (Exception e) {
            plugin.getLogger().warning("등록 알림 전송 실패: " + e.getMessage());
        }
    }

    private Role registeredRole(Guild guild) {
        return settings.registeredRoleId().isEmpty() ? null : guild.getRoleById(settings.registeredRoleId());
    }
}