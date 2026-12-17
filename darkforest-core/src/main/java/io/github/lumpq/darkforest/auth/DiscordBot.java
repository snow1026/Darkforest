package io.github.lumpq.darkforest.auth;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.messages.MessageRequest;
import org.jspecify.annotations.NonNull;

import java.awt.*;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.List;

/** JDA 연결과 디스코드 명령어 처리 */
public final class DiscordBot extends ListenerAdapter {
    private final Darkforest plugin;
    private final AuthService auth;
    private final AuthSettings settings;
    private volatile JDA jda;
    private volatile boolean closed;

    public DiscordBot(Darkforest plugin, AuthService auth, AuthSettings settings) {
        this.plugin = plugin;
        this.auth = auth;
        this.settings = settings;
    }

    /** 비동기 스레드에서 호출 */
    public void start() {
        try {
            // 입력값이 그대로 @everyone 등을 호출하지 못하도록 멘션 차단
            MessageRequest.setDefaultMentions(EnumSet.noneOf(Message.MentionType.class));
            EnumSet<GatewayIntent> intents = EnumSet.noneOf(GatewayIntent.class);
            if (!settings.slash()) {
                intents.add(GatewayIntent.GUILD_MESSAGES);
                intents.add(GatewayIntent.MESSAGE_CONTENT);   // 개발자 포털에서도 켜야 함
            }
            JDA built = JDABuilder.createLight(settings.token(), intents)
                    .addEventListeners(this)
                    .build();
            jda = built;
            if (closed) built.shutdownNow();
        } catch (Exception e) {
            plugin.getLogger().severe("디스코드 봇 시작 실패 (토큰을 확인하세요): " + e.getMessage());
        }
    }

    public void shutdown() {
        closed = true;
        JDA current = jda;
        if (current == null) return;
        current.shutdown();
        try {
            if (!current.awaitShutdown(Duration.ofSeconds(5))) current.shutdownNow();
        } catch (InterruptedException e) {
            current.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // ------------------------------------------------------------ 준비
    @Override
    public void onReady(ReadyEvent event) {
        Guild guild = event.getJDA().getGuildById(settings.guildId());
        if (guild == null) {
            plugin.getLogger().severe("봇이 guild-id 서버에 없습니다: " + settings.guildId());
            return;
        }
        try {
            List<SlashCommandData> commands = new ArrayList<>();
            if (settings.slash()) {
                for (AuthSettings.Action action : AuthSettings.Action.values()) {
                    var format = settings.commands().get(action);
                    SlashCommandData data = Commands.slash(format.name(), description(action));
                    for (String arg : format.args()) {
                        if (arg.equals("minecraft")) {
                            data.addOption(OptionType.STRING, "minecraftname", "마인크래프트 닉네임", true);
                        } else {
                            data.addOption(OptionType.STRING, "username", "사용할 이름(userName)", true);
                        }
                    }
                    commands.add(data);
                }
            }
            // "!" 방식이면 빈 목록을 보내 이전에 만든 / 명령어를 지움
            guild.updateCommands().addCommands(commands).queue(
                    ok -> plugin.getLogger().info("디스코드 봇 준비 완료 (" + guild.getName() + ")"),
                    error -> plugin.getLogger().severe("디스코드 명령어 등록 실패: " + error.getMessage()));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe("auth.commands 의 명령어 이름이 잘못되었습니다: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ 슬래시 명령어
    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent event) {
        if (!settings.slash() || event.getGuild() == null || !event.getGuild().getId().equals(settings.guildId())) return;
        AuthSettings.Action action = action(event.getName());
        Member member = event.getMember();
        if (action == null || member == null) return;

        String denied = check(action, member, event.getChannel().getId());
        if (denied != null) {
            event.reply(denied).setEphemeral(true).queue();
            return;
        }
        Map<String, String> args = new HashMap<>();
        OptionMapping minecraft = event.getOption("minecraftname");
        OptionMapping userName = event.getOption("username");
        if (minecraft != null) args.put("minecraft", minecraft.getAsString().trim());
        if (userName != null) args.put("username", userName.getAsString().trim());

        MessageChannel channel = event.getChannel();
        // 3초 안에 응답해야 하므로 먼저 defer 후 비동기 처리
        event.deferReply(true).queue(hook -> async(() -> {
            AuthService.Result result = execute(action, member, args);
            hook.sendMessage(result.message()).setEphemeral(true).queue();
            if (action == AuthSettings.Action.REGISTER && result.ok()) announce(result.user(), channel);
        }));
    }

    // ------------------------------------------------------------ "!" 명령어
    @Override
    public void onMessageReceived(@NonNull MessageReceivedEvent event) {
        if (settings.slash() || !event.isFromGuild() || event.getAuthor().isBot() || !event.getGuild().getId().equals(settings.guildId())) return;
        String raw = event.getMessage().getContentRaw().trim();
        if (!raw.startsWith(settings.prefix())) return;

        String[] parts = raw.substring(settings.prefix().length()).trim().split("\\s+");
        AuthSettings.Action action = action(parts[0].toLowerCase(Locale.ROOT));
        Member member = event.getMember();
        if (action == null || member == null) return;

        Message message = event.getMessage();
        String denied = check(action, member, event.getChannel().getId());
        var format = settings.commands().get(action);
        if (denied == null && parts.length - 1 != format.args().size()) denied = "사용법: " + settings.usage(action);
        if (denied != null) {
            message.reply(denied).mentionRepliedUser(false).queue();
            return;
        }
        String[] values = Arrays.copyOfRange(parts, 1, parts.length);
        Map<String, String> args = new HashMap<>();
        for (int i = 0; i < values.length; i++) args.put(format.args().get(i), values[i]);

        MessageChannel channel = event.getChannel();
        async(() -> {
            AuthService.Result result = execute(action, member, args);
            if (action == AuthSettings.Action.REGISTER && result.ok()) {
                announce(result.user(), channel);
                // 경고(닉네임 변경 실패 등)가 있으면 함께 알림
                if (result.message().contains("\n")) message.reply(result.message()).mentionRepliedUser(false).queue();
            } else {
                message.reply(result.message()).mentionRepliedUser(false).queue();
            }
        });
    }

    // ------------------------------------------------------------ 공통 처리
    private AuthSettings.Action action(String name) {
        for (var entry : settings.commands().entrySet()) {
            if (entry.getValue().name().equals(name)) return entry.getKey();
        }
        return null;
    }

    private boolean isAdmin(Member member) {
        return member.hasPermission(Permission.ADMINISTRATOR) || hasAnyRole(member, settings.adminRoleIds());
    }

    private static boolean hasAnyRole(Member member, List<String> ids) {
        return member.getRoles().stream().anyMatch(role -> ids.contains(role.getId()));
    }

    /** 실행할 수 없으면 사유, 가능하면 null */
    private String check(AuthSettings.Action action, Member member, String channelId) {
        boolean admin = isAdmin(member);
        if (action != AuthSettings.Action.REGISTER) return admin ? null : settings.message("no-permission");
        if (admin) return null;
        if (!settings.commandChannelId().isEmpty() && !settings.commandChannelId().equals(channelId)) {
            return settings.message("wrong-channel");
        }
        if (!settings.registerRoleIds().isEmpty() && !hasAnyRole(member, settings.registerRoleIds())) {
            return settings.message("no-permission");
        }
        return null;
    }

    private AuthService.Result execute(AuthSettings.Action action, Member member, Map<String, String> args) {
        String userName = args.get("username");
        return switch (action) {
            case REGISTER -> auth.register(
                    new AuthService.Requester(member.getId(), member.getUser().getName(), member.getNickname(), isAdmin(member), "discord:" + member.getId()),
                    args.get("minecraft"), userName);
            case DELETE -> auth.delete(userName);
            case BLOCK -> auth.block(userName);
            case UNBLOCK -> auth.unblock(userName);
            case STOP -> auth.setRegistrationOpen(false);
            case START -> auth.setRegistrationOpen(true);
        };
    }

    private void async(Runnable task) {
        if (plugin.isEnabled()) PlatformScheduler.runAsync(plugin, task);
    }

    private static String description(AuthSettings.Action action) {
        return switch (action) {
            case REGISTER -> "마인크래프트 아바타를 등록합니다";
            case DELETE -> "[관리자] 등록을 삭제합니다";
            case BLOCK -> "[관리자] 다시 등록하지 못하게 차단합니다";
            case UNBLOCK -> "[관리자] 차단을 해제합니다";
            case STOP -> "[관리자] 모든 등록을 정지합니다";
            case START -> "[관리자] 등록을 다시 시작합니다";
        };
    }

    // ------------------------------------------------------------ 닉네임 / 역할
    /** 등록 직후 닉네임 변경과 역할 지급. 실패하면 안내 문구 반환 (비동기 전용) */
    public String applyMember(AuthUser user) {
        Guild guild = guild();
        if (guild == null || user.discordId().isEmpty()) return null;
        List<String> warnings = new ArrayList<>();
        try {
            Member member = guild.retrieveMemberById(user.discordId()).complete();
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

    /** 등록 삭제 시 이전 닉네임 복구와 역할 회수 */
    public void restoreMember(AuthUser user) {
        Guild guild = guild();
        if (guild == null || user.discordId().isEmpty()) return;
        // 같은 사람이 다른 아바타를 더 가지고 있으면 그대로 둠
        if (auth.store().countByDiscord(user.discordId()) > 0) return;
        guild.retrieveMemberById(user.discordId()).queue(member -> {
            try {
                if (settings.renameDiscord()) {
                    member.modifyNickname(user.previousNickname()).queue(null, e -> plugin.getLogger().warning("닉네임 복구 실패: " + e.getMessage()));
                }
                Role role = registeredRole(guild);
                if (role != null) {
                    guild.removeRoleFromMember(UserSnowflake.fromId(user.discordId()), role).queue(null, e -> plugin.getLogger().warning("역할 회수 실패: " + e.getMessage()));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("디스코드 복구 실패: " + e.getMessage());
            }
        }, error -> plugin.getLogger().warning("디스코드 멤버 조회 실패: " + error.getMessage()));
    }

    /** 등록 정보 + 마인크래프트 얼굴. log-channel-id 가 있으면 거기로, 없으면 fallback 채널로 */
    public void announce(AuthUser user, MessageChannel fallback) {
        Guild guild = guild();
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
            channel.sendMessageEmbeds(built).queue(null, e -> plugin.getLogger().warning("등록 알림 전송 실패: " + e.getMessage()));
        } catch (Exception e) {
            plugin.getLogger().warning("등록 알림 전송 실패: " + e.getMessage());
        }
    }

    private Guild guild() {
        JDA current = jda;
        return current == null ? null : current.getGuildById(settings.guildId());
    }

    private Role registeredRole(Guild guild) {
        return settings.registeredRoleId().isEmpty() ? null : guild.getRoleById(settings.registeredRoleId());
    }
}
