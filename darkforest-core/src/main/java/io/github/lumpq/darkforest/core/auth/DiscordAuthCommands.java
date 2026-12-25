package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Handles Discord commands that manage authentication registrations. */
final class DiscordAuthCommands {
    private final JavaPlugin plugin;
    private final AuthService auth;
    private final AuthSettings settings;
    private final DiscordPermissionPolicy permissions;
    private final DiscordMemberService members;
    private final java.util.function.BiConsumer<Member, String> audit;

    DiscordAuthCommands(DarkforestImpl darkforest, AuthService auth, AuthSettings settings, DiscordPermissionPolicy permissions, DiscordMemberService members) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.settings = settings;
        this.permissions = permissions;
        this.members = members;
        this.audit = (member, text) -> darkforest.audit().add(io.github.lumpq.darkforest.core.admin.AuditLog.Type.DISCORD, "Discord: " + member.getUser().getName(), text);
    }

    void handleSlash(SlashCommandInteractionEvent event) {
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
            if (action == AuthSettings.Action.REGISTER && result.ok()) members.announce(result.user(), channel);
        }));
    }

    void handleMessage(MessageReceivedEvent event, String[] parts) {
        AuthSettings.Action action = parts.length == 0 ? null : action(parts[0].toLowerCase(Locale.ROOT));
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
                members.announce(result.user(), channel);
                // 경고(닉네임 변경 실패 등)가 있으면 함께 알림
                if (result.message().contains("\n")) message.reply(result.message()).mentionRepliedUser(false).queue();
            } else {
                message.reply(result.message()).mentionRepliedUser(false).queue();
            }
        });
    }

    private AuthSettings.Action action(String name) {
        for (var entry : settings.commands().entrySet()) {
            if (entry.getValue().name().equals(name)) return entry.getKey();
        }
        return null;
    }

    /** Returns the denial message, or null when the member may perform the action. */
    private String check(AuthSettings.Action action, Member member, String channelId) {
        boolean admin = permissions.isAdmin(member);
        if (action != AuthSettings.Action.REGISTER) return admin ? null : settings.message("no-permission");
        if (admin) return null;
        if (!settings.commandChannelId().isEmpty() && !settings.commandChannelId().equals(channelId)) {
            return settings.message("wrong-channel");
        }
        if (!permissions.hasRegistrationRole(member)) return settings.message("no-permission");
        return null;
    }

    private AuthService.Result execute(AuthSettings.Action action, Member member, Map<String, String> args) {
        String userName = args.get("username");
        if (action != AuthSettings.Action.REGISTER) audit.accept(member, settings.commands().get(action).name() + (userName == null ? "" : " " + userName));
        return switch (action) {
            case REGISTER -> auth.register(
                    new AuthService.Requester(member.getId(), member.getUser().getName(), member.getNickname(),
                            permissions.isAdmin(member), "discord:" + member.getId()),
                    args.get("minecraft"), userName);
            case DELETE -> auth.delete(userName);
            case BLOCK -> auth.block(userName);
            case UNBLOCK -> auth.unblock(userName);
            case STOP -> auth.setRegistrationOpen(false);
            case START -> auth.setRegistrationOpen(true);
        };
    }

    private void async(Runnable task) {
        if (plugin.isEnabled()) Scheduler.runAsync(plugin, task);
    }
}
