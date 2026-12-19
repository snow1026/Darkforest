package io.github.lumpq.darkforest.auth;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.family.FamilyData;
import io.github.lumpq.darkforest.family.FamilySettings;
import io.github.lumpq.darkforest.family.FamilyService;
import io.github.lumpq.darkforest.scheduler.Schedular;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.messages.MessageRequest;
import org.jspecify.annotations.NonNull;

import java.awt.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** JDA 연결과 디스코드 명령어 처리 */
public final class DiscordBot extends ListenerAdapter {
    private final Darkforest plugin;
    private final AuthService auth;
    private final AuthSettings settings;
    private volatile JDA jda;
    private volatile boolean closed;
    private final Map<String, EvaluationSession> evaluationSessions = new ConcurrentHashMap<>();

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
        if (plugin.families != null) plugin.families.syncDiscordChannels();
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
                commands.add(familyCommand());
            }
            if (settings.evaluation().enabled()) {
                commands.add(Commands.slash(settings.evaluation().commandName(), "인증 사용자 유저 평가를 시작합니다"));
            }
            // "!" 방식이면 빈 목록을 보내 이전에 만든 / 명령어를 지움
            guild.updateCommands().addCommands(commands).queue(
                    ignored -> plugin.getLogger().info("디스코드 봇 준비 완료 (" + guild.getName() + ")"),
                    error -> plugin.getLogger().severe("디스코드 명령어 등록 실패: " + error.getMessage()));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().severe("auth.commands 의 명령어 이름이 잘못되었습니다: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ 슬래시 명령어
    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || !event.getGuild().getId().equals(settings.guildId())) return;
        if (event.getName().equals(settings.evaluation().commandName())) {
            handleEvaluationStart(event);
            return;
        }
        if (!settings.slash()) return;
        if (event.getName().equals("family")) {
            handleFamilySlash(event);
            return;
        }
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

    @Override
    public void onButtonInteraction(@NonNull ButtonInteractionEvent event) {
        String[] parts = event.getComponentId().split(":", -1);
        if (parts.length != 6 || !parts[0].equals("eval")) return;
        EvaluationSession session = evaluationSessions.get(parts[1]);
        if (session == null) {
            event.reply("이 평가 세션은 더 이상 활성 상태가 아닙니다.").setEphemeral(true).queue();
            return;
        }
        int reviewerIndex;
        int targetIndex;
        int criterionIndex;
        int score;
        try {
            reviewerIndex = Integer.parseInt(parts[2]);
            targetIndex = Integer.parseInt(parts[3]);
            criterionIndex = Integer.parseInt(parts[4]);
            score = Integer.parseInt(parts[5]);
        } catch (NumberFormatException e) {
            event.reply("잘못된 평가 버튼입니다.").setEphemeral(true).queue();
            return;
        }
        EvaluationParticipant participant = session.participants.get(reviewerIndex);
        if (participant == null || event.getGuild() == null
                || !event.getGuild().getId().equals(settings.guildId())
                || !participant.reviewer.discordId().equals(event.getUser().getId())
                || !participant.channel.getId().equals(event.getChannel().getId())) {
            event.reply("이 평가 버튼을 사용할 수 없습니다.").setEphemeral(true).queue();
            return;
        }
        synchronized (participant) {
            if (participant.completed || participant.processing || participant.targetIndex != targetIndex
                    || participant.criterionIndex != criterionIndex || score < 1 || score > 5
                    || targetIndex >= participant.targets.size() || criterionIndex >= session.settings.criteria().size()) {
                event.reply("이미 처리했거나 현재 평가 단계와 다른 버튼입니다.").setEphemeral(true).queue();
                return;
            }
            participant.processing = true;
        }

        event.deferReply(true).queue(hook -> async(() -> {
            AuthUser target = participant.targets.get(targetIndex);
            EvaluationSettings.Criterion criterion = session.settings.criteria().get(criterionIndex);
            try {
                auth.store().recordEvaluation(target.uniqueId(), participant.reviewer.uniqueId(), session.id,
                        criterion.key(), score);
                boolean nextTarget;
                boolean finished;
                synchronized (participant) {
                    participant.criterionIndex++;
                    nextTarget = participant.criterionIndex >= session.settings.criteria().size();
                    if (nextTarget) {
                        participant.targetIndex++;
                        participant.criterionIndex = 0;
                    }
                    finished = participant.targetIndex >= participant.targets.size();
                    participant.processing = false;
                    if (finished) participant.completed = true;
                }
                hook.editOriginal(session.settings.saved()).queue();
                if (finished) {
                    participant.channel.sendMessage(session.settings.completed()).queue();
                    session.participantCompleted();
                } else if (nextTarget) {
                    sendTarget(session, participant);
                } else {
                    sendQuestion(session, participant);
                }
            } catch (Exception e) {
                synchronized (participant) {
                    participant.processing = false;
                }
                plugin.getLogger().warning("유저 평가 저장 실패: " + e.getMessage());
                hook.editOriginal("평가를 저장하지 못했습니다. 다시 시도해 주세요.").queue();
            }
        }));
    }

    private void handleEvaluationStart(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> auth.startEvaluation().whenComplete((message, error) -> {
            String result = error == null ? message : "평가 시작 실패: " + error.getMessage();
            hook.sendMessage(result).setEphemeral(true).queue();
        }));
    }

    public CompletableFuture<String> startEvaluation() {
        EvaluationSettings evaluation = settings.evaluation();
        if (!evaluation.enabled()) return CompletableFuture.completedFuture("유저 평가 기능이 비활성화되어 있습니다.");
        Guild guild = guild();
        if (guild == null) return CompletableFuture.completedFuture("Discord 서버 연결이 준비되지 않았습니다.");
        if (!evaluationSessions.isEmpty()) return CompletableFuture.completedFuture("이미 유저 평가가 진행 중입니다.");
        TextChannel resultChannel = evaluation.resultChannelId().isBlank()
                ? null : guild.getTextChannelById(evaluation.resultChannelId());
        if (resultChannel == null) {
            return CompletableFuture.completedFuture("evaluation.yml의 evaluation.discord.result-channel-id 에 결과를 보낼 텍스트 채널 ID를 설정하세요.");
        }

        List<AuthUser> registered = auth.store().all();
        List<AuthUser> reviewers = registered.stream().filter(user -> !user.discordId().isBlank()).toList();
        if (reviewers.isEmpty()) return CompletableFuture.completedFuture("Discord 계정이 연결된 인증 등록자가 없습니다.");
        if (reviewers.size() != registered.size()) {
            return CompletableFuture.completedFuture("모든 인증 등록자에게 Discord 계정을 연결한 뒤 평가를 시작하세요.");
        }

        String sessionId = UUID.randomUUID().toString().replace("-", "");
        EvaluationSession session = new EvaluationSession(sessionId, evaluation, registered, resultChannel);
        EnumSet<Permission> noPermissions = EnumSet.noneOf(Permission.class);
        EnumSet<Permission> deny = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND);
        EnumSet<Permission> botAllow = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_HISTORY);

        return guild.createCategory(limitName(evaluation.categoryName()))
                .addPermissionOverride(guild.getPublicRole(), noPermissions, deny)
                .addPermissionOverride(guild.getSelfMember(), botAllow, noPermissions)
                .submit()
                .thenCompose(category -> {
                    session.category = category;
                    return createEvaluationChannels(guild, category, registered, reviewers, session);
                })
                .exceptionally(error -> {
                    session.abort();
                    plugin.getLogger().warning("유저 평가 채널 생성 실패: " + error.getMessage());
                    return "유저 평가 채널을 만들지 못했습니다. 봇의 채널 관리 권한을 확인하세요.";
                });
    }

    private CompletableFuture<String> createEvaluationChannels(Guild guild, Category category, List<AuthUser> registered,
                                                                List<AuthUser> reviewers, EvaluationSession session) {
        evaluationSessions.put(session.id, session);
        List<CompletableFuture<Void>> creations = new ArrayList<>();
        for (int i = 0; i < reviewers.size(); i++) {
            AuthUser reviewer = reviewers.get(i);
            int reviewerIndex = i;
            CompletableFuture<Void> creation = guild.retrieveMemberById(reviewer.discordId()).submit()
                    .thenCompose(member -> {
                        String name = channelName(session.settings.channelName(), reviewer);
                        EnumSet<Permission> allowMember = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_HISTORY);
                        EnumSet<Permission> denyMember = EnumSet.of(Permission.MESSAGE_SEND);
                        return guild.createTextChannel(name).setParent(category)
                                .addPermissionOverride(member, allowMember, denyMember)
                                .submit()
                                .thenAccept(channel -> {
                                    List<AuthUser> targets = registered.stream()
                                            .filter(user -> !user.uuid().equals(reviewer.uuid())).toList();
                                    EvaluationParticipant participant = new EvaluationParticipant(reviewer, channel, targets, reviewerIndex);
                                    session.participants.put(reviewerIndex, participant);
                                    startParticipant(session, participant);
                                });
                    }).exceptionally(error -> {
                        plugin.getLogger().warning("평가 채널을 만들 수 없습니다 (" + reviewer.userName() + "): " + error.getMessage());
                        return null;
                    });
            creations.add(creation);
        }
        return CompletableFuture.allOf(creations.toArray(CompletableFuture[]::new)).thenApply(ignored -> {
            int created = session.participants.size();
            int skipped = reviewers.size() - created;
            if (skipped > 0) {
                session.abort();
                return "모든 등록자에게 평가 채널을 만들지 못해 평가를 취소했습니다. 봇의 채널 관리 권한과 Discord 서버 등록 상태를 확인하세요.";
            }
            session.creationComplete = true;
            session.cleanupIfComplete();
            return "유저 평가를 시작했습니다. 채널 " + created + "개를 생성했습니다.";
        });
    }

    public void syncFamily(FamilyData family, String joinedUserName) {
        FamilySettings familySettings = FamilySettings.from(plugin.getConfig());
        if (closed || !familySettings.discordEnabled()) return;
        Guild guild = guild();
        if (guild == null) return;

        String categoryName = familyChannelName(familySettings.discordCategoryFormat(), family.familyName());
        Category existing = guild.getCategoriesByName(categoryName, true).stream().findFirst().orElse(null);
        EnumSet<Permission> deny = familyDenyPermissions();
        EnumSet<Permission> botAllow = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_HISTORY, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
        CompletableFuture<Category> categoryFuture = existing == null
                ? guild.createCategory(categoryName)
                        .addPermissionOverride(guild.getPublicRole(), EnumSet.noneOf(Permission.class), deny)
                        .addPermissionOverride(guild.getSelfMember(), botAllow, EnumSet.noneOf(Permission.class))
                        .submit()
                : CompletableFuture.completedFuture(existing);

        categoryFuture.thenCompose(category -> {
            List<CompletableFuture<?>> permissions = new ArrayList<>();
            for (Role role : guild.getRoles()) {
                permissions.add(category.upsertPermissionOverride(role).deny(deny).submit());
            }
            permissions.add(category.upsertPermissionOverride(guild.getSelfMember()).grant(botAllow).submit());
            List<AuthUser> members = auth.store().all().stream()
                    .filter(user -> family.contains(user.userName()) && !user.discordId().isBlank()).toList();
            Set<String> allowedIds = new HashSet<>();
            for (AuthUser user : members) {
                allowedIds.add(user.discordId());
                CompletableFuture<Void> permission = guild.retrieveMemberById(user.discordId()).submit()
                        .thenCompose(member -> category.upsertPermissionOverride(member)
                                .grant(familyMemberPermissions()).submit().thenApply(ignored -> (Void) null))
                        .exceptionally(error -> {
                            plugin.getLogger().warning("가문 Discord 권한을 설정하지 못했습니다 (" + user.userName() + "): " + error.getMessage());
                            return null;
                        });
                permissions.add(permission);
            }
            for (PermissionOverride override : category.getPermissionOverrides()) {
                if (!override.isMemberOverride() || allowedIds.contains(override.getId())) continue;
                Member formerMember = override.getMember();
                if (formerMember != null) {
                    permissions.add(category.upsertPermissionOverride(formerMember).deny(deny).submit());
                } else {
                    permissions.add(guild.retrieveMemberById(override.getId()).submit()
                            .thenCompose(member -> category.upsertPermissionOverride(member).deny(deny).submit())
                            .exceptionally(error -> null));
                }
            }
            return CompletableFuture.allOf(permissions.toArray(CompletableFuture[]::new))
                    .thenCompose(ignored -> ensureFamilyChannels(guild, category, familySettings, family));
        }).thenAccept(channel -> {
            if (joinedUserName == null || joinedUserName.isBlank()) return;
            String message = familySettings.discordJoinMessage()
                    .replace("{family}", family.familyName()).replace("{username}", joinedUserName);
            if (!message.isBlank()) channel.sendMessage(limitText(message, 2000)).queue();
        }).exceptionally(error -> {
            plugin.getLogger().warning("가문 Discord 공간을 동기화하지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
            return null;
        });
    }

    public void removeFamily(String familyName) {
        Guild guild = guild();
        if (guild == null) return;
        FamilySettings familySettings = FamilySettings.from(plugin.getConfig());
        String name = familyChannelName(familySettings.discordCategoryFormat(), familyName);
        for (Category category : guild.getCategoriesByName(name, true)) {
            for (TextChannel channel : category.getTextChannels()) channel.delete().queue();
            for (VoiceChannel channel : category.getVoiceChannels()) channel.delete().queue();
            category.delete().queue();
        }
    }

    private CompletableFuture<TextChannel> ensureFamilyChannels(Guild guild, Category category,
                                                                 FamilySettings familySettings, FamilyData family) {
        String textName = familyChannelName(familySettings.discordTextChannelFormat(), family.familyName());
        String voiceName = familyChannelName(familySettings.discordVoiceChannelFormat(), family.familyName());
        CompletableFuture<TextChannel> text = category.getTextChannels().stream()
                .filter(channel -> channel.getName().equals(textName)).findFirst()
                .map(CompletableFuture::completedFuture)
                .orElseGet(() -> guild.createTextChannel(textName).setParent(category).submit());
        CompletableFuture<VoiceChannel> voice = category.getVoiceChannels().stream()
                .filter(channel -> channel.getName().equals(voiceName)).findFirst()
                .map(CompletableFuture::completedFuture)
                .orElseGet(() -> guild.createVoiceChannel(voiceName).setParent(category).submit());
        return text.thenCombine(voice, (textChannel, voiceChannel) -> textChannel);
    }

    private static EnumSet<Permission> familyDenyPermissions() {
        return EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    private static EnumSet<Permission> familyMemberPermissions() {
        return EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_HISTORY,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK);
    }

    private static String familyChannelName(String template, String familyName) {
        String value = (template == null ? "{family}" : template).replace("{family}", familyName)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]+", "-")
                .replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
        return limitName(value.isBlank() ? familyName : value);
    }

    private void startParticipant(EvaluationSession session, EvaluationParticipant participant) {
        participant.channel.sendMessage(fillTemplate(session.settings.introduction(), Map.of(
                "username", participant.reviewer.userName(), "targetName", "", "minecraftName", "", "criterion", "", "score", "")))
                .queue(ignored -> {
                    if (session.aborted) return;
                    if (participant.targets.isEmpty()) {
                        participant.channel.sendMessage(session.settings.noTargets()).queue();
                        participant.completed = true;
                        session.participantCompleted();
                    } else {
                        sendTarget(session, participant);
                    }
                }, error -> plugin.getLogger().warning("평가 안내 전송 실패: " + error.getMessage()));
    }

    private void sendTarget(EvaluationSession session, EvaluationParticipant participant) {
        AuthUser target = participant.targets.get(participant.targetIndex);
        Map<String, String> replacements = Map.of(
                "username", participant.reviewer.userName(),
                "targetName", target.userName(),
                "minecraftName", target.minecraftName(),
                "criterion", "",
                "score", "");
        String title = fillTemplate(session.settings.targetTitle(), replacements);
        String description = fillTemplate(session.settings.targetDescription(), replacements);
        EmbedBuilder embed = new EmbedBuilder().setTitle(limitText(title, 256)).setDescription(limitText(description, 4096))
                .setColor(new Color(0x5865F2)).setThumbnail(AuthService.fill(settings.faceUrl(), target));
        participant.channel.sendMessageEmbeds(embed.build()).queue(ignored -> sendQuestion(session, participant),
                error -> plugin.getLogger().warning("평가 대상 정보 전송 실패: " + error.getMessage()));
    }

    private void sendQuestion(EvaluationSession session, EvaluationParticipant participant) {
        AuthUser target = participant.targets.get(participant.targetIndex);
        EvaluationSettings.Criterion criterion = session.settings.criteria().get(participant.criterionIndex);
        String prompt = fillTemplate(session.settings.question(), Map.of(
                "username", participant.reviewer.userName(),
                "targetName", target.userName(),
                "minecraftName", target.minecraftName(),
                "criterion", criterion.name(),
                "score", ""));
        List<Button> buttons = new ArrayList<>();
        for (int score = 1; score <= 5; score++) {
            String id = "eval:" + session.id + ":" + participant.index + ":" + participant.targetIndex + ":"
                    + participant.criterionIndex + ":" + score;
            String label = fillTemplate(session.settings.button(), Map.of("username", participant.reviewer.userName(),
                    "targetName", target.userName(), "minecraftName", target.minecraftName(),
                    "criterion", criterion.name(), "score", Integer.toString(score)));
            if (label.isBlank()) label = score + "점";
            buttons.add(Button.primary(id, limitText(label, 80)));
        }
        participant.channel.sendMessage(limitText(prompt, 2000)).addComponents(ActionRow.of(buttons)).queue(null,
                error -> plugin.getLogger().warning("평가 버튼 전송 실패: " + error.getMessage()));
    }

    private static String fillTemplate(String template, Map<String, String> values) {
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return result;
    }

    private MessageEmbed evaluationResult(EvaluationSession session, AuthUser target) {
        AuthUser current = auth.store().byUuid(target.uniqueId());
        if (current != null) target = current;
        Map<String, String> replacements = Map.of(
                "username", target.userName(),
                "targetName", target.userName(),
                "minecraftName", target.minecraftName(),
                "criterion", "",
                "score", "");
        String title = fillTemplate(session.settings.targetTitle(), replacements);
        String description = fillTemplate(session.settings.targetDescription(), replacements);
        Map<String, Double> averages = target.evaluationAverages().getOrDefault(session.id, Map.of());
        List<String> lines = new ArrayList<>();
        for (EvaluationSettings.Criterion criterion : session.settings.criteria()) {
            Double average = averages.get(criterion.key());
            String score = average == null ? null : formatAverage(average);
            String template = score == null ? session.settings.resultUnrated() : session.settings.resultScore();
            lines.add(fillTemplate(template, Map.of(
                    "username", target.userName(),
                    "targetName", target.userName(),
                    "minecraftName", target.minecraftName(),
                    "criterion", criterion.name(),
                    "score", score == null ? "" : score)));
        }
        String fullDescription = description.isBlank() ? String.join("\n", lines)
                : description + (lines.isEmpty() ? "" : "\n" + String.join("\n", lines));
        return new EmbedBuilder().setTitle(limitText(title, 256))
                .setDescription(limitText(fullDescription, 4096))
                .setColor(new Color(0x5865F2))
                .setThumbnail(AuthService.fill(settings.faceUrl(), target))
                .build();
    }

    private static String formatAverage(double average) {
        return BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private void publishEvaluationResults(EvaluationSession session) {
        String completedMessage = session.settings.resultsCompleted();
        CompletableFuture<Void> reports = completedMessage.isBlank()
                ? CompletableFuture.completedFuture(null)
                : session.resultChannel.sendMessage(completedMessage).submit().thenApply(ignored -> (Void) null);
        for (AuthUser target : session.registered) {
            reports = reports.thenCompose(ignored -> session.resultChannel.sendMessageEmbeds(evaluationResult(session, target))
                    .submit().thenApply(message -> (Void) null));
        }
        reports.thenCompose(ignored -> deleteEvaluationSpace(session.category))
                .whenComplete((ignored, error) -> {
                    if (error != null) {
                        plugin.getLogger().warning("유저 평가 결과를 게시하지 못해 평가 채널을 보존합니다: " + error.getMessage());
                    }
                    evaluationSessions.remove(session.id, session);
                });
    }

    private CompletableFuture<Void> deleteEvaluationSpace(Category category) {
        if (category == null) return CompletableFuture.completedFuture(null);
        List<CompletableFuture<Void>> deletions = new ArrayList<>();
        for (TextChannel channel : category.getTextChannels()) {
            deletions.add(channel.delete().submit().exceptionally(error -> {
                plugin.getLogger().warning("평가 채널을 삭제하지 못했습니다 (" + channel.getName() + "): " + error.getMessage());
                return null;
            }));
        }
        for (VoiceChannel channel : category.getVoiceChannels()) {
            deletions.add(channel.delete().submit().exceptionally(error -> {
                plugin.getLogger().warning("평가 음성 채널을 삭제하지 못했습니다 (" + channel.getName() + "): " + error.getMessage());
                return null;
            }));
        }
        return CompletableFuture.allOf(deletions.toArray(CompletableFuture[]::new))
                .thenCompose(ignored -> category.delete().submit().exceptionally(error -> {
                    plugin.getLogger().warning("평가 카테고리를 삭제하지 못했습니다: " + error.getMessage());
                    return null;
                }));
    }

    private static String channelName(String template, AuthUser user) {
        String value = template.replace("{username}", user.userName()).replace("{uuid}", user.uuid())
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]+", "-")
                .replaceAll("-{2,}", "-").replaceAll("^-|-$", "");
        return limitName(value.isBlank() ? "유저평가" : value);
    }

    private static String limitName(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) return "유저평가";
        return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
    }

    private static String limitText(String value, int maxLength) {
        if (value == null) return "";
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    private final class EvaluationSession {
        private final String id;
        private final EvaluationSettings settings;
        private final List<AuthUser> registered;
        private final TextChannel resultChannel;
        private final Map<Integer, EvaluationParticipant> participants = new ConcurrentHashMap<>();
        private final AtomicInteger completedParticipants = new AtomicInteger();
        private final AtomicBoolean finalizing = new AtomicBoolean();
        private volatile boolean creationComplete;
        private volatile boolean aborted;
        private volatile Category category;

        private EvaluationSession(String id, EvaluationSettings settings, List<AuthUser> registered, TextChannel resultChannel) {
            this.id = id;
            this.settings = settings;
            this.registered = List.copyOf(registered);
            this.resultChannel = resultChannel;
        }

        private void participantCompleted() {
            completedParticipants.incrementAndGet();
            cleanupIfComplete();
        }

        private void cleanupIfComplete() {
            if (creationComplete && !participants.isEmpty() && completedParticipants.get() >= participants.size()
                    && finalizing.compareAndSet(false, true)) {
                publishEvaluationResults(this);
            }
        }

        private void abort() {
            aborted = true;
            evaluationSessions.remove(id, this);
            deleteEvaluationSpace(category);
        }
    }

    private final class EvaluationParticipant {
        private final AuthUser reviewer;
        private final TextChannel channel;
        private final List<AuthUser> targets;
        private final int index;
        private int targetIndex;
        private int criterionIndex;
        private boolean processing;
        private volatile boolean completed;

        private EvaluationParticipant(AuthUser reviewer, TextChannel channel, List<AuthUser> targets, int index) {
            this.reviewer = reviewer;
            this.channel = channel;
            this.targets = targets;
            this.index = index;
        }
    }

    // ------------------------------------------------------------ "!" 명령어
    @Override
    public void onMessageReceived(@NonNull MessageReceivedEvent event) {
        if (settings.slash() || !event.isFromGuild() || event.getAuthor().isBot() || !event.getGuild().getId().equals(settings.guildId())) return;
        String raw = event.getMessage().getContentRaw().trim();
        if (!raw.startsWith(settings.prefix())) return;

        String[] parts = raw.substring(settings.prefix().length()).trim().split("\\s+");
        if (parts.length > 0 && (parts[0].equalsIgnoreCase("family") || parts[0].equalsIgnoreCase("가문"))) {
            handleFamilyMessage(event, parts);
            return;
        }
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

    private void handleFamilySlash(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        String subcommand = event.getSubcommandName();
        if (member == null || subcommand == null) return;
        if (!isAdmin(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> async(() -> {
            FamilyService.Result result = executeFamily(subcommand, option(event, "familyname"),
                    option(event, "leadername"), option(event, "membername"),
                    option(event, "prefix"), option(event, "description"), integerOption(event, "count"),
                    option(event, "setting"), option(event, "value"));
            hook.sendMessage(result.message()).setEphemeral(true).queue();
        }));
    }

    private void handleFamilyMessage(MessageReceivedEvent event, String[] parts) {
        Message message = event.getMessage();
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin(member)) {
            message.reply(settings.message("no-permission")).mentionRepliedUser(false).queue();
            return;
        }
        String action = parts.length > 1 ? familyAction(parts[1]) : "";
        String[] args = Arrays.copyOfRange(parts, Math.min(parts.length, 2), parts.length);
        if (action.equals("settings")) {
            if (args.length == 0) {
                action = "";
            } else {
                action = familyAction(args[0]);
                args = Arrays.copyOfRange(args, 1, args.length);
            }
        }
        String finalAction = action;
        String[] finalArgs = args;
        async(() -> {
            FamilyService.Result result;
            try {
                result = executeFamilyMessage(finalAction, finalArgs);
            } catch (IllegalArgumentException e) {
                result = new FamilyService.Result(false, "가문 명령 사용법: 가문 생성 <leaderName> | 가문 삭제 <familyName> | 가문 멤버 <familyName> <memberName> | 가문 리더 <familyName> <leaderName> | 가문 추방 <familyName> <memberName> | 가문 목록 | 가문 정보 <familyName> | 가문 설정 <접두사|소개|최대인원> ...");
            }
            message.reply(result.message()).mentionRepliedUser(false).queue();
        });
    }

    private FamilyService.Result executeFamilyMessage(String action, String[] args) {
        FamilyService families = plugin.families;
        if (families == null) return new FamilyService.Result(false, "가문 서비스를 사용할 수 없습니다.");
        return switch (action) {
            case "create" -> {
                if (args.length == 1) yield families.create(args[0], args[0]);
                if (args.length == 2) yield families.create(args[0], args[1]);
                throw new IllegalArgumentException();
            }
            case "create-empty" -> args.length == 1 ? families.create(args[0], null) : throwUsage();
            case "remove" -> args.length == 1 ? families.remove(args[0]) : throwUsage();
            case "member" -> args.length == 2 ? families.addMember(args[0], args[1]) : throwUsage();
            case "leader" -> args.length == 2 ? families.setLeader(args[0], args[1]) : throwUsage();
            case "kick" -> args.length == 2 ? families.removeMember(args[0], args[1]) : throwUsage();
            case "list" -> families.listFamilies();
            case "info" -> args.length == 1 ? families.info(args[0]) : throwUsage();
            case "prefix" -> args.length >= 2 ? families.setPrefix(args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length))) : throwUsage();
            case "description" -> args.length >= 2 ? families.setDescription(args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length))) : throwUsage();
            case "max-members" -> args.length == 2 ? families.setMaxMembers(args[0], Integer.parseInt(args[1])) : throwUsage();
            default -> throwUsage();
        };
    }

    private FamilyService.Result executeFamily(String action, String familyName, String leaderName,
                                               String memberName, String prefix, String description, long count,
                                               String setting, String value) {
        FamilyService families = plugin.families;
        if (families == null) return new FamilyService.Result(false, "가문 서비스를 사용할 수 없습니다.");
        return switch (action) {
            case "create" -> families.create(familyName, leaderName);
            case "create-empty" -> families.create(familyName, null);
            case "create-for-leader" -> families.create(leaderName, leaderName);
            case "remove" -> families.remove(familyName);
            case "member" -> families.addMember(familyName, memberName);
            case "leader" -> families.setLeader(familyName, leaderName);
            case "kick" -> families.removeMember(familyName, memberName);
            case "list" -> families.listFamilies();
            case "info" -> families.info(familyName);
            case "prefix" -> families.setPrefix(familyName, prefix);
            case "description" -> families.setDescription(familyName, description);
            case "max-members" -> count < Integer.MIN_VALUE || count > Integer.MAX_VALUE
                    ? new FamilyService.Result(false, "최대 인원은 0 이상의 정수로 입력하세요.")
                    : families.setMaxMembers(familyName, (int) count);
            case "settings" -> executeFamilySetting(families, familyName, setting, value);
            default -> new FamilyService.Result(false, "알 수 없는 가문 명령입니다.");
        };
    }

    private static FamilyService.Result executeFamilySetting(FamilyService families, String familyName,
                                                               String setting, String value) {
        if (setting == null || value == null) return new FamilyService.Result(false, "설정, 가문 이름, 값을 모두 입력하세요.");
        return switch (setting.toLowerCase(Locale.ROOT)) {
            case "prefix" -> families.setPrefix(familyName, value);
            case "description" -> families.setDescription(familyName, value);
            case "max-members" -> {
                try {
                    yield families.setMaxMembers(familyName, Integer.parseInt(value));
                } catch (NumberFormatException e) {
                    yield new FamilyService.Result(false, "최대 인원은 0 이상의 정수로 입력하세요.");
                }
            }
            default -> new FamilyService.Result(false, "설정은 prefix, description, max-members 중 하나여야 합니다.");
        };
    }

    private static FamilyService.Result throwUsage() {
        throw new IllegalArgumentException("invalid family command");
    }

    private static String option(SlashCommandInteractionEvent event, String name) {
        OptionMapping option = event.getOption(name);
        return option == null ? null : option.getAsString().trim();
    }

    private static long integerOption(SlashCommandInteractionEvent event, String name) {
        OptionMapping option = event.getOption(name);
        return option == null ? 0 : option.getAsLong();
    }


    private static String familyAction(String action) {
        return switch (action.toLowerCase(Locale.ROOT)) {
            case "create", "생성" -> "create";
            case "create-empty", "빈가문" -> "create-empty";
            case "remove", "delete", "삭제" -> "remove";
            case "member", "멤버", "추가" -> "member";
            case "leader", "리더" -> "leader";
            case "kick", "추방" -> "kick";
            case "list", "목록" -> "list";
            case "info", "정보" -> "info";
            case "prefix", "접두사", "선행사" -> "prefix";
            case "description", "소개" -> "description";
            case "max-members", "최대인원", "최대멤버" -> "max-members";
            case "settings", "설정" -> "settings";
            default -> "";
        };
    }

    private static SlashCommandData familyCommand() {
        return Commands.slash("family", "가문 관리 명령어")
                .addSubcommands(
                        new SubcommandData("create", "가문을 만들고 선택적으로 리더를 지정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "leadername", "인증 userName 리더 (선택)", false),
                        new SubcommandData("create-empty", "리더와 멤버가 없는 가문을 만듭니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("create-for-leader", "leaderName을 이름으로 가문을 만들고 리더로 지정합니다")
                                .addOption(OptionType.STRING, "leadername", "인증 userName", true),
                        new SubcommandData("remove", "가문을 삭제합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("member", "인증된 사용자를 멤버로 추가합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "membername", "인증 userName", true),
                        new SubcommandData("leader", "리더가 없는 가문에 리더를 지정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "leadername", "인증 userName", true),
                        new SubcommandData("kick", "멤버를 가문에서 추방합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "membername", "인증 userName", true),
                        new SubcommandData("list", "가문 목록을 표시합니다"),
                        new SubcommandData("info", "가문 정보를 표시합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("prefix", "MiniMessage 접두사를 설정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "prefix", "MiniMessage 접두사", true),
                        new SubcommandData("description", "가문 소개를 설정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "description", "가문 소개", true),
                        new SubcommandData("max-members", "가문 최대 인원을 설정합니다 (0은 무제한)")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.INTEGER, "count", "최대 인원", true),
                        new SubcommandData("settings", "가문 설정을 변경합니다")
                                .addOption(OptionType.STRING, "setting", "prefix, description, max-members 중 설정", true)
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "value", "설정 값", true));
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
        if (plugin.isEnabled()) Schedular.runAsync(plugin, task);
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
