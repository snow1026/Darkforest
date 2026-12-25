package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.council.Vote;
import io.github.lumpq.darkforest.core.council.VoteService;
import io.github.lumpq.darkforest.core.family.FamilyData;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 가문 채널의 현황판과 투표. 메시지를 올리고 고치며, 투표 버튼과 명령어를 처리합니다. */
final class DiscordCouncil {
    private static final String BUTTON = "df-vote";

    private final DarkforestImpl darkforest;
    private final AuthSettings settings;
    private final Supplier<Guild> guild;
    private final Consumer<Runnable> async;

    DiscordCouncil(DarkforestImpl darkforest, AuthSettings settings, Supplier<Guild> guild, Consumer<Runnable> async) {
        this.darkforest = darkforest;
        this.settings = settings;
        this.guild = guild;
        this.async = async;
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }
    private void warn(String what, Throwable error) { darkforest.plugin().getLogger().warning(what + ": " + DiscordRules.reason(error)); }

    private TextChannel channel(FamilyData family) {
        Guild server = guild.get();
        return server == null || family == null || family.discordTextChannelId().isBlank() ? null : server.getTextChannelById(family.discordTextChannelId());
    }

    private int color(String path, int fallback) {
        String value = config().getString(path, "").replace("#", "").trim();
        return value.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(value, 16) : fallback;
    }

    private static String cut(String text, int max) { return text.length() > max ? text.substring(0, max - 1) + "…" : text; }

    // ------------------------------------------------------------ 현황판
    /** @param done 올린 메시지 ID. 실패했으면 null */
    void board(FamilyData family, String lastChannel, String messageId, String title, String text, Consumer<String> done) {
        TextChannel channel = channel(family);
        if (channel == null) {
            done.accept(null);
            return;
        }
        MessageEmbed embed = new EmbedBuilder().setTitle(cut(title, 256)).setDescription(cut(text, 4000)).setColor(color("family.board.color", 0x7fe0c8)).setTimestamp(java.time.Instant.now()).build();
        // 지워졌거나 채널이 바뀌었으면 새로 올림
        CompletableFuture<String> posted = messageId.isBlank() || !channel.getId().equals(lastChannel) ? fresh(channel, embed)
                : CompletableFuture.completedFuture(channel).thenCompose(target -> target.editMessageEmbedsById(messageId, embed).submit()).handle((message, error) -> error)
                .thenCompose(error -> error == null ? CompletableFuture.completedFuture(messageId) : missing(error) ? fresh(channel, embed) : CompletableFuture.failedFuture(error));
        posted.whenComplete((id, error) -> {
            if (error != null) warn("가문 현황판을 올리지 못했습니다 (" + family.familyName() + ")", error);
            done.accept(error == null ? id : null);
        });
    }

    private static boolean missing(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && !(cause instanceof net.dv8tion.jda.api.exceptions.ErrorResponseException)) cause = cause.getCause();
        return cause instanceof net.dv8tion.jda.api.exceptions.ErrorResponseException response && response.getErrorResponse() == net.dv8tion.jda.api.requests.ErrorResponse.UNKNOWN_MESSAGE;
    }

    private CompletableFuture<String> fresh(TextChannel channel, MessageEmbed embed) {
        return CompletableFuture.completedFuture(channel).thenCompose(target -> target.sendMessageEmbeds(embed).setAllowedMentions(List.<Message.MentionType>of()).submit()).thenApply(message -> {
            if (config().getBoolean("family.board.pin", true)) message.pin().queue(pinned -> { }, error -> warn("현황판을 고정하지 못했습니다. 봇에게 메시지 고정(메시지 관리) 권한이 필요합니다", error));
            return message.getId();
        });
    }

    // ------------------------------------------------------------ 투표
    private MessageEmbed embed(Vote vote, String title, String text, int color) {
        VoteService votes = darkforest.votes();
        return new EmbedBuilder().setTitle(cut(title, 256)).setDescription(cut(text, 4000)).setColor(color).setFooter(cut(votes.turnout(vote), 2000)).build();
    }

    static String id(Vote vote, int option) { return BUTTON + ":" + vote.id() + ":" + (vote.approval() ? "a" : "v") + ":" + option; }

    void vote(Vote vote, String messageId, BiConsumer<String, String> saved) {
        FamilyData family = darkforest.familyService().store().byName(vote.family());
        TextChannel channel = channel(family);
        if (channel == null) {
            saved.accept(null, null);
            return;
        }
        VoteService votes = darkforest.votes();
        MessageEmbed embed = embed(vote, "🗳️ " + votes.title(vote), String.join("\n", votes.lines(vote)) + "\n\n" + config().getString("family.vote.discord.footer", "").replace("<time>", "<t:" + vote.endsAt() / 1000 + ":R>").replace("<player>", vote.starter()), color("family.vote.discord.color", 0x7fb8f0));
        List<Button> buttons = new ArrayList<>();
        List<Vote.Option> options = vote.options();
        for (int i = 0; i < options.size(); i++) buttons.add(Button.primary(id(vote, i), cut(options.get(i).label(), 80)));
        List<ActionRow> rows = new ArrayList<>();
        for (int i = 0; i < buttons.size(); i += 5) rows.add(ActionRow.of(buttons.subList(i, Math.min(buttons.size(), i + 5))));
        if (messageId.isBlank()) send(channel, embed, rows, saved);
        else CompletableFuture.completedFuture(channel).thenCompose(target -> target.editMessageEmbedsById(messageId, embed).setComponents(rows).submit()).whenComplete((message, error) -> {
            if (error == null) saved.accept(channel.getId(), messageId);
            else if (missing(error)) send(channel, embed, rows, saved);
            else {
                warn("투표를 고치지 못했습니다 (" + vote.family() + ")", error);
                saved.accept(null, null);
            }
        });
    }

    private void send(TextChannel channel, MessageEmbed embed, List<ActionRow> rows, BiConsumer<String, String> saved) {
        CompletableFuture.completedFuture(channel).thenCompose(target -> target.sendMessageEmbeds(embed).setComponents(rows).setAllowedMentions(List.<Message.MentionType>of()).submit()).whenComplete((message, error) -> {
            if (error == null) saved.accept(channel.getId(), message.getId());
            else {
                warn("투표를 올리지 못했습니다 (" + channel.getName() + ")", error);
                saved.accept(null, null);
            }
        });
    }

    /** 버튼을 없애고 결과를 적은 뒤, 채널에도 새 글로 알림 */
    void close(Vote vote, String messageId, String outcome, String summary, boolean announce) {
        FamilyData family = darkforest.familyService().store().byName(vote.family());
        TextChannel channel = channel(family);
        if (channel == null) return;
        int color = outcome.equals("passed") ? 0x57c26b : outcome.equals("cancelled") ? 0x9aa5b1 : 0xe0574a;
        if (!messageId.isBlank()) CompletableFuture.completedFuture(channel).thenCompose(target -> target.editMessageEmbedsById(messageId, embed(vote, "🗳️ " + vote.question(), String.join("\n", darkforest.votes().lines(vote)) + "\n\n**" + summary + "**", color)).setComponents(List.<ActionRow>of()).submit())
                .exceptionally(error -> null);
        if (announce && !outcome.equals("cancelled")) CompletableFuture.completedFuture(channel).thenCompose(target -> target.sendMessage(cut(summary, 2000)).setAllowedMentions(List.<Message.MentionType>of()).submit()).exceptionally(error -> {
            warn("투표 결과를 알리지 못했습니다 (" + vote.family() + ")", error);
            return null;
        });
    }

    // ------------------------------------------------------------ 버튼과 명령어
    /** 이 Discord 계정으로 등록한 이름. 여러 개면 family 에 속한 이름. 없으면 null */
    private String nameOf(String discordId, String family) {
        List<String> names = darkforest.auth().store().all().stream().filter(user -> discordId.equals(user.discordId())).map(AuthUser::userName).toList();
        FamilyData data = family == null ? null : darkforest.familyService().store().byName(family);
        return names.stream().filter(name -> data != null ? data.contains(name) : darkforest.familyService().store().containing(name) != null).findFirst().orElse(null);
    }

    /** @return 이 기능의 버튼이면 true */
    boolean button(ButtonInteractionEvent event) {
        String[] parts = event.getComponentId().split(":", -1);
        if (parts.length != 4 || !parts[0].equals(BUTTON)) return false;
        event.deferReply(true).queue(hook -> async.accept(() -> hook.sendMessage(cast(event.getUser().getId(), parts)).setEphemeral(true).queue()));
        return true;
    }

    /** @param parts 버튼 ID를 나눈 것 */
    String cast(String discordId, String[] parts) {
        VoteService votes = darkforest.votes();
        Vote vote = votes == null ? null : votes.byId(parts[1]);
        String ended = config().getString("family.vote.discord.ended", "이미 끝난 투표입니다.");
        if (vote == null || vote.approval() != parts[2].equals("a") || !parts[3].matches("\\d{1,2}")) return ended;
        String name = nameOf(discordId, vote.family());
        return name == null ? config().getString("family.vote.discord.not-member", "이 가문의 구성원만 투표할 수 있습니다.") : votes.cast(name, vote.id(), Integer.parseInt(parts[3])).message();
    }

    String command() { return name("command", "투표"); }

    private String name(String key, String fallback) {
        String value = config().getString("family.vote.discord." + key, fallback).trim().toLowerCase(Locale.ROOT);
        return value.matches("[\\p{L}\\p{N}_-]{1,32}") ? value : fallback;
    }

    private String sub(String type) { return name("names." + type, switch (type) { case "leader" -> "리더"; case "kick" -> "추방"; case "redeem" -> "재획득"; default -> "질문"; }); }

    boolean enabled() { return config().getBoolean("family.vote.enabled", true) && config().getBoolean("family.vote.discord.enabled", true) && darkforest.votes() != null; }

    SlashCommandData slash() {
        SlashCommandData command = Commands.slash(command(), "가문 투표를 시작합니다");
        for (String type : VoteService.TYPES) {
            if (!darkforest.votes().enabled(type)) continue;
            SubcommandData sub = new SubcommandData(sub(type), switch (type) {
                case "leader" -> "리더를 바꾸는 투표를 시작합니다";
                case "kick" -> "구성원을 추방하는 투표를 시작합니다";
                case "redeem" -> "파일런을 다시 얻으려고 추방할 사람을 정합니다";
                default -> "의견을 묻는 투표를 시작합니다";
            });
            if (type.equals("leader") || type.equals("kick")) sub.addOption(OptionType.STRING, "사용자", "구성원의 등록 이름", true);
            if (type.equals("question")) {
                sub.addOption(OptionType.STRING, "질문", "물어볼 내용", true);
                sub.addOption(OptionType.STRING, "선택지", "쉼표로 나눈 선택지. 비우면 찬성과 반대", false);
            }
            command.addSubcommands(sub);
        }
        return command;
    }

    void slash(SlashCommandInteractionEvent event) {
        String type = VoteService.TYPES.stream().filter(entry -> sub(entry).equals(event.getSubcommandName())).findFirst().orElse(null);
        OptionMapping user = event.getOption("사용자");
        OptionMapping question = event.getOption("질문");
        OptionMapping options = event.getOption("선택지");
        String target = user != null ? user.getAsString() : question == null ? "" : question.getAsString().replace('|', '/') + (options == null ? "" : " | " + options.getAsString());
        event.deferReply(true).queue(hook -> async.accept(() -> hook.sendMessage(start(event.getUser().getId(), type, target)).setEphemeral(true).queue()));
    }

    /** !투표 리더 이름, !투표 질문 내용 | 선택지, 선택지 */
    void message(MessageReceivedEvent event, String[] parts) {
        String type = parts.length < 2 ? null : VoteService.TYPES.stream().filter(entry -> sub(entry).equalsIgnoreCase(parts[1])).findFirst().orElse(null);
        String target = parts.length < 3 ? "" : String.join(" ", java.util.Arrays.copyOfRange(parts, 2, parts.length));
        async.accept(() -> event.getMessage().reply(type == null ? "사용법: " + settings.prefix() + command() + " <" + String.join("|", VoteService.TYPES.stream().map(this::sub).toList()) + "> [내용]" : start(event.getAuthor().getId(), type, target)).mentionRepliedUser(false).queue());
    }

    String start(String discordId, String type, String target) {
        String name = nameOf(discordId, null);
        if (type == null || name == null) return config().getString("family.vote.discord.not-member", "이 가문의 구성원만 투표할 수 있습니다.");
        return darkforest.votes().start(name, type, target).message();
    }
}
