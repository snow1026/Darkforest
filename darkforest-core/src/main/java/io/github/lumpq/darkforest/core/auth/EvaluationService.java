package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.awt.Color;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Runs evaluation sessions, handles ratings, and publishes completed results. */
public final class EvaluationService {
    private final JavaPlugin plugin;
    private final AuthService auth;
    private final AuthSettings settings;
    private final Supplier<Guild> guildSupplier;
    private final Predicate<Member> isAdmin;
    private final EvaluationSessionStore sessionStore;
    private final EvaluationResultRenderer resultRenderer;
    private final Map<String, EvaluationSession> sessions = new ConcurrentHashMap<>();
    private final AtomicBoolean starting = new AtomicBoolean();
    private volatile boolean sessionStoreBroken;

    public EvaluationService(DarkforestImpl darkforest, AuthService auth, AuthSettings settings, Supplier<Guild> guildSupplier, Predicate<Member> isAdmin) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.settings = settings;
        this.guildSupplier = guildSupplier;
        this.isAdmin = isAdmin;
        this.sessionStore = new EvaluationSessionStore(plugin.getDataFolder().toPath());
        this.resultRenderer = new EvaluationResultRenderer(auth);
    }

    public void handleStart(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin.test(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> auth.startEvaluation().whenComplete((message, error) -> {
            String result = error == null ? message : "평가 시작 실패: " + error.getMessage();
            hook.sendMessage(result).setEphemeral(true).queue();
        }));
    }

    public void handleCancel(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin.test(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> cancelEvaluation().whenComplete((message, error) ->
                hook.sendMessage(error == null ? message : "평가 취소 실패: " + error.getMessage()).setEphemeral(true).queue()));
    }

    public void handleMessage(MessageReceivedEvent event, boolean cancel) {
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin.test(member)) {
            event.getMessage().reply(settings.message("no-permission")).mentionRepliedUser(false).queue();
            return;
        }
        CompletableFuture<String> result = cancel ? cancelEvaluation() : startEvaluation();
        result.whenComplete((message, error) -> event.getMessage()
                .reply(error == null ? message : "평가 처리 실패: " + error.getMessage())
                .mentionRepliedUser(false).queue());
    }

    public void handleButton(ButtonInteractionEvent event) {
        String[] parts = event.getComponentId().split(":", -1);
        if (parts.length != 6 || !parts[0].equals("eval")) return;
        EvaluationSession session = sessions.get(parts[1]);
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
        } catch (NumberFormatException exception) {
            event.reply("잘못된 평가 버튼입니다.").setEphemeral(true).queue();
            return;
        }
        EvaluationParticipant participant = session.participants.get(reviewerIndex);
        if (participant == null || participant.channel == null || session.cancelled() || event.getGuild() == null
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
            int previousTargetIndex = participant.targetIndex;
            int previousCriterionIndex = participant.criterionIndex;
            boolean finished;
            boolean nextTarget;
            try {
                if (session.cancelled()) throw new IllegalStateException("평가 세션이 취소되었습니다.");
                auth.store().recordEvaluation(target.uniqueId(), participant.reviewer.uniqueId(), session.id,
                        criterion.key(), score);
                synchronized (participant) {
                    participant.criterionIndex++;
                    nextTarget = participant.criterionIndex >= session.settings.criteria().size();
                    if (nextTarget) {
                        participant.targetIndex++;
                        participant.criterionIndex = 0;
                    }
                    finished = participant.targetIndex >= participant.targets.size();
                    participant.promptReady = false;
                    if (finished) participant.completed = true;
                }
                session.persist();
            } catch (Exception exception) {
                synchronized (participant) {
                    participant.targetIndex = previousTargetIndex;
                    participant.criterionIndex = previousCriterionIndex;
                    participant.completed = false;
                    participant.promptReady = true;
                    participant.processing = false;
                }
                plugin.getLogger().warning("유저 평가 저장 실패: " + exception.getMessage());
                hook.editOriginal("평가를 저장하지 못했습니다. 다시 시도해 주세요.").queue();
                return;
            }
            synchronized (participant) {
                participant.processing = false;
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
        }));
    }

    public CompletableFuture<String> startEvaluation() {
        EvaluationSettings evaluation = settings.evaluation();
        if (!evaluation.enabled()) return CompletableFuture.completedFuture("유저 평가 기능이 비활성화되어 있습니다.");
        if (sessionStoreBroken) return CompletableFuture.completedFuture("저장된 평가 세션 파일을 읽지 못했습니다. 파일을 확인한 뒤 서버를 재시작하세요.");
        if (!starting.compareAndSet(false, true)) return CompletableFuture.completedFuture("평가 세션을 준비하고 있습니다.");
        Guild guild = guildSupplier.get();
        if (guild == null) {
            starting.set(false);
            return CompletableFuture.completedFuture("Discord 서버 연결이 준비되지 않았습니다.");
        }
        if (!sessions.isEmpty()) {
            starting.set(false);
            return CompletableFuture.completedFuture("이미 유저 평가가 진행 중입니다.");
        }
        TextChannel resultChannel = evaluation.resultChannelId().isBlank()
                ? null : guild.getTextChannelById(evaluation.resultChannelId());
        if (resultChannel == null) {
            starting.set(false);
            return CompletableFuture.completedFuture("evaluation.yml의 evaluation.discord.result-channel-id 에 결과를 보낼 텍스트 채널 ID를 설정하세요.");
        }

        List<AuthUser> registered = auth.store().all();
        List<AuthUser> reviewers = registered.stream().filter(user -> !user.discordId().isBlank()).toList();
        if (reviewers.isEmpty()) {
            starting.set(false);
            return CompletableFuture.completedFuture("Discord 계정이 연결된 인증 등록자가 없습니다.");
        }
        if (reviewers.size() != registered.size()) {
            starting.set(false);
            return CompletableFuture.completedFuture("모든 인증 등록자에게 Discord 계정을 연결한 뒤 평가를 시작하세요.");
        }

        String sessionId = UUID.randomUUID().toString().replace("-", "");
        EvaluationSession session = new EvaluationSession(this, sessionId, evaluation, registered, resultChannel);
        for (int i = 0; i < reviewers.size(); i++) {
            AuthUser reviewer = reviewers.get(i);
            List<AuthUser> targets = registered.stream().filter(user -> !user.uuid().equals(reviewer.uuid())).toList();
            session.participants.put(i, new EvaluationParticipant(reviewer, null, targets, i));
        }
        sessions.put(session.id, session);
        try {
            session.persist();
        } catch (RuntimeException exception) {
            sessions.remove(session.id, session);
            starting.set(false);
            return CompletableFuture.completedFuture("평가 세션을 저장하지 못했습니다: " + exception.getMessage());
        }

        return createCategory(guild, evaluation.categoryName()).thenCompose(category -> {
            session.category = category;
            session.persist();
            return createEvaluationChannels(guild, category, session);
        }).exceptionally(error -> {
            session.abort();
            plugin.getLogger().warning("유저 평가 채널 생성 실패: " + error.getMessage());
            return "유저 평가 채널을 만들지 못했습니다. 봇의 채널 관리 권한을 확인하세요.";
        }).whenComplete((message, error) -> starting.set(false));
    }

    private CompletableFuture<Category> createCategory(Guild guild, String name) {
        EnumSet<Permission> noPermissions = EnumSet.noneOf(Permission.class);
        EnumSet<Permission> deny = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND);
        EnumSet<Permission> botAllow = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_HISTORY);
        return guild.createCategory(limitName(name))
                .addPermissionOverride(guild.getPublicRole(), noPermissions, deny)
                .addPermissionOverride(guild.getSelfMember(), botAllow, noPermissions).submit();
    }

    private CompletableFuture<String> createEvaluationChannels(Guild guild, Category category, EvaluationSession session) {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (EvaluationParticipant participant : session.participants.values().stream()
                .sorted(java.util.Comparator.comparingInt(value -> value.index)).toList()) {
            chain = chain.thenCompose(ignored -> {
                if (session.cancelled()) return CompletableFuture.completedFuture(null);
                return guild.retrieveMemberById(participant.reviewer.discordId()).submit()
                        .thenCompose(member -> createParticipantChannel(guild, category, member, session, participant))
                        .thenAccept(channel -> {
                            participant.channel = channel;
                            participant.channelId = channel.getId();
                            session.persist();
                            startParticipant(session, participant);
                        });
            });
        }
        return chain.thenCompose(ignored -> {
            if (session.cancelled()) return finishCancellation(session);
            session.creationComplete = true;
            session.persist();
            session.participantCompleted();
            return CompletableFuture.completedFuture("유저 평가를 시작했습니다. 채널 " + session.participants.size() + "개를 생성했습니다.");
        });
    }

    private CompletableFuture<TextChannel> createParticipantChannel(Guild guild, Category category, Member member,
                                                                      EvaluationSession session, EvaluationParticipant participant) {
        String name = channelName(session.settings.channelName(), participant.reviewer);
        EnumSet<Permission> allowMember = EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_HISTORY);
        EnumSet<Permission> denyMember = EnumSet.of(Permission.MESSAGE_SEND);
        return guild.createTextChannel(name).setParent(category)
                .addPermissionOverride(member, allowMember, denyMember).submit();
    }

    public void restore(Guild guild) {
        if (guild == null || !settings.evaluation().enabled() || !sessions.isEmpty()) return;
        EvaluationSessionStore.Snapshot snapshot;
        try {
            snapshot = sessionStore.load();
        } catch (Exception exception) {
            sessionStoreBroken = true;
            plugin.getLogger().severe("저장된 평가 세션을 복구할 수 없습니다. 기존 파일은 보존합니다: " + exception.getMessage());
            return;
        }
        if (snapshot == null) return;

        try {
            List<AuthUser> registered = snapshot.registeredUserUuids.stream()
                    .map(UUID::fromString).map(auth.store()::byUuid).toList();
            if (registered.stream().anyMatch(user -> user == null)) {
                throw new IllegalStateException("세션 참가자 중 인증 저장소에 없는 사용자가 있습니다.");
            }
            TextChannel resultChannel = guild.getTextChannelById(snapshot.resultChannelId);
            EvaluationSession session = new EvaluationSession(this, snapshot, registered, resultChannel);
            for (EvaluationSessionStore.ParticipantSnapshot saved : snapshot.participants) {
                AuthUser reviewer = auth.store().byUuid(UUID.fromString(saved.reviewerUuid));
                List<AuthUser> targets = saved.targetUuids.stream().map(UUID::fromString)
                        .map(auth.store()::byUuid).toList();
                if (reviewer == null || targets.stream().anyMatch(user -> user == null)
                        || saved.targetIndex > targets.size()
                        || saved.criterionIndex >= session.settings.criteria().size()) {
                    throw new IllegalStateException("저장된 평가 참가자 진행 상태가 유효하지 않습니다.");
                }
                EvaluationParticipant participant = new EvaluationParticipant(reviewer, null, targets, saved.index);
                participant.channelId = saved.channelId;
                participant.targetIndex = saved.targetIndex;
                participant.criterionIndex = saved.criterionIndex;
                participant.completed = saved.completed;
                participant.introductionSent = saved.introductionSent;
                participant.promptReady = saved.promptReady;
                session.participants.put(participant.index, participant);
            }
            session.category = guild.getCategoryById(snapshot.categoryId);
            sessions.put(session.id, session);
            if (session.cancelled()) {
                finishCancellation(session);
                return;
            }
            if (session.status.equals("FINALIZING")) {
                publishEvaluationResults(session);
                return;
            }
            if (session.category == null) {
                createCategory(guild, session.settings.categoryName()).thenAccept(category -> {
                    session.category = category;
                    session.persist();
                    restoreChannels(guild, session);
                }).exceptionally(error -> {
                    plugin.getLogger().warning("유저 평가 카테고리 복구 실패: " + error.getMessage());
                    return null;
                });
            } else {
                restoreChannels(guild, session);
            }
        } catch (Exception exception) {
            sessionStoreBroken = true;
            plugin.getLogger().severe("저장된 평가 세션의 참가자 정보를 복구할 수 없습니다. 평가 취소 또는 파일 확인이 필요합니다: "
                    + exception.getMessage());
        }
    }

    private void restoreChannels(Guild guild, EvaluationSession session) {
        starting.set(true);
        session.creationComplete = false;
        try {
            session.persist();
        } catch (RuntimeException exception) {
            starting.set(false);
            plugin.getLogger().severe("평가 복구 상태를 저장하지 못했습니다: " + exception.getMessage());
            return;
        }
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (EvaluationParticipant participant : session.participants.values().stream()
                .sorted(java.util.Comparator.comparingInt(value -> value.index)).toList()) {
            chain = chain.thenCompose(ignored -> {
                if (session.cancelled()) return CompletableFuture.completedFuture(null);
                TextChannel existing = participant.channelId == null ? null : guild.getTextChannelById(participant.channelId);
                if (existing != null) {
                    participant.channel = existing;
                    return CompletableFuture.completedFuture(null);
                }
                return guild.retrieveMemberById(participant.reviewer.discordId()).submit()
                        .thenCompose(member -> createParticipantChannel(guild, session.category, member, session, participant))
                        .thenAccept(channel -> {
                            participant.channel = channel;
                            participant.channelId = channel.getId();
                            session.persist();
                        });
            });
        }
        chain.thenCompose(ignored -> {
            if (session.cancelled()) return finishCancellation(session).thenApply(message -> null);
            session.creationComplete = true;
            session.persist();
            for (EvaluationParticipant participant : session.participants.values()) {
                if (!participant.completed && (!participant.introductionSent || !participant.promptReady)) {
                    startParticipant(session, participant);
                }
            }
            session.participantCompleted();
            return CompletableFuture.<Void>completedFuture(null);
        }).exceptionally(error -> {
            plugin.getLogger().warning("유저 평가 채널 복구 실패: " + error.getMessage());
            return null;
        }).whenComplete((ignored, error) -> starting.set(false));
    }

    private void startParticipant(EvaluationSession session, EvaluationParticipant participant) {
        if (session.cancelled() || participant.completed || participant.channel == null) return;
        if (participant.targets.isEmpty()) {
            CompletableFuture<?> introduction = participant.introductionSent
                    ? CompletableFuture.completedFuture(null)
                    : participant.channel.sendMessage(fillTemplate(session.settings.introduction(), Map.of(
                            "username", participant.reviewer.userName(), "targetName", "", "minecraftName", "", "criterion", "", "score", "")))
                    .submit().thenAccept(ignored -> participant.introductionSent = true);
            introduction.thenCompose(ignored -> participant.channel.sendMessage(session.settings.noTargets()).submit())
                    .whenComplete((ignored, error) -> {
                        if (error != null) {
                            plugin.getLogger().warning("평가 안내 전송 실패: " + error.getMessage());
                            return;
                        }
                        participant.completed = true;
                        session.persist();
                        session.participantCompleted();
                    });
            return;
        }
        if (!participant.introductionSent) {
            participant.channel.sendMessage(fillTemplate(session.settings.introduction(), Map.of(
                            "username", participant.reviewer.userName(), "targetName", "", "minecraftName", "", "criterion", "", "score", "")))
                    .submit().whenComplete((ignored, error) -> {
                        if (error != null) {
                            plugin.getLogger().warning("평가 안내 전송 실패: " + error.getMessage());
                            return;
                        }
                        participant.introductionSent = true;
                        session.persist();
                        ensurePrompt(session, participant);
                    });
        } else if (!participant.promptReady) {
            ensurePrompt(session, participant);
        }
    }

    private void ensurePrompt(EvaluationSession session, EvaluationParticipant participant) {
        if (session.cancelled() || participant.completed || participant.channel == null || participant.promptReady) return;
        if (participant.targetIndex >= participant.targets.size()) {
            participant.completed = true;
            session.persist();
            session.participantCompleted();
            return;
        }
        sendTarget(session, participant);
    }

    private CompletableFuture<Void> sendTarget(EvaluationSession session, EvaluationParticipant participant) {
        AuthUser target = participant.targets.get(participant.targetIndex);
        Map<String, String> replacements = Map.of(
                "username", participant.reviewer.userName(), "targetName", target.userName(),
                "minecraftName", target.minecraftName(), "criterion", "", "score", "");
        String title = fillTemplate(session.settings.targetTitle(), replacements);
        String description = fillTemplate(session.settings.targetDescription(), replacements);
        EmbedBuilder embed = new EmbedBuilder().setTitle(limitText(title, 256)).setDescription(limitText(description, 4096))
                .setColor(new Color(0x5865F2)).setThumbnail(AuthService.fill(settings.faceUrl(), target));
        return participant.channel.sendMessageEmbeds(embed.build()).submit()
                .thenCompose(ignored -> sendQuestion(session, participant))
                .exceptionally(error -> {
                    plugin.getLogger().warning("평가 대상 정보 전송 실패: " + error.getMessage());
                    return null;
                });
    }

    private CompletableFuture<Void> sendQuestion(EvaluationSession session, EvaluationParticipant participant) {
        AuthUser target = participant.targets.get(participant.targetIndex);
        EvaluationSettings.Criterion criterion = session.settings.criteria().get(participant.criterionIndex);
        String prompt = fillTemplate(session.settings.question(), Map.of(
                "username", participant.reviewer.userName(), "targetName", target.userName(),
                "minecraftName", target.minecraftName(), "criterion", criterion.name(), "score", ""));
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
        return participant.channel.sendMessage(limitText(prompt, 2000)).addComponents(ActionRow.of(buttons)).submit()
                .thenAccept(ignored -> {
                    participant.promptReady = true;
                    session.persist();
                }).exceptionally(error -> {
                    plugin.getLogger().warning("평가 버튼 전송 실패: " + error.getMessage());
                    return null;
                });
    }


    void publishEvaluationResults(EvaluationSession session) {
        if (session.cancelled() || !session.finalizing.compareAndSet(false, true)) return;
        try {
            if (!session.status.equals("FINALIZING")) {
                session.status = "FINALIZING";
                session.persist();
            }
        } catch (RuntimeException exception) {
            session.finalizing.set(false);
            return;
        }
        if (session.resultChannel == null) {
            session.finalizing.set(false);
            plugin.getLogger().warning("평가 결과 채널이 없어 게시를 보류합니다. 설정을 복구한 뒤 서버를 재시작하거나 평가를 취소하세요.");
            return;
        }

        CompletableFuture<Void> reports = CompletableFuture.completedFuture(null);
        if (!session.resultAnnouncementSent) {
            reports = session.settings.resultsCompleted().isBlank()
                    ? reports
                    : reports.thenCompose(ignored -> session.resultChannel.sendMessage(session.settings.resultsCompleted())
                    .submit().thenApply(message -> null));
            reports = reports.thenRun(() -> {
                session.resultAnnouncementSent = true;
                session.persist();
            });
        }
        for (int i = session.resultIndex; i < session.registered.size(); i++) {
            int resultIndex = i;
            AuthUser target = session.registered.get(i);
            reports = reports.thenCompose(ignored -> session.resultChannel.sendMessageEmbeds(
                            resultRenderer.render(session.settings, session.id, target))
                    .submit().thenAccept(message -> {
                        session.resultIndex = resultIndex + 1;
                        session.persist();
                    }));
        }
        reports.thenCompose(ignored -> deleteEvaluationSpace(session.category))
                .thenRun(() -> {
                    try {
                        sessionStore.clear();
                        sessions.remove(session.id, session);
                    } catch (Exception exception) {
                        throw new java.util.concurrent.CompletionException(exception);
                    }
                }).whenComplete((ignored, error) -> {
                    session.finalizing.set(false);
                    if (error != null) {
                        plugin.getLogger().warning("유저 평가 결과 게시/정리를 완료하지 못했습니다. 세션을 보존합니다: " + error.getMessage());
                    }
                });
    }

    private CompletableFuture<Void> deleteEvaluationSpace(Category category) {
        if (category == null) return CompletableFuture.completedFuture(null);
        List<CompletableFuture<Void>> deletions = new ArrayList<>();
        for (TextChannel channel : category.getTextChannels()) {
            deletions.add(channel.delete().submit().thenApply(ignored -> (Void) null));
        }
        for (VoiceChannel channel : category.getVoiceChannels()) {
            deletions.add(channel.delete().submit().thenApply(ignored -> (Void) null));
        }
        return CompletableFuture.allOf(deletions.toArray(CompletableFuture[]::new))
                .thenCompose(ignored -> category.delete().submit().thenApply(deleted -> (Void) null));
    }

    public CompletableFuture<String> cancelEvaluation() {
        EvaluationSession session = sessions.values().stream().findFirst().orElse(null);
        if (session == null) {
            if (sessionStoreBroken) return CompletableFuture.completedFuture("저장된 평가 세션 파일을 읽지 못했습니다. 수동으로 확인해야 합니다.");
            return CompletableFuture.completedFuture("취소할 평가 세션이 없습니다.");
        }
        if (session.finalizing.get()) {
            return CompletableFuture.completedFuture("평가 결과를 게시하는 중에는 취소할 수 없습니다.");
        }
        try {
            session.status = "CANCELLED";
            session.persist();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("평가 취소 상태 저장 실패. 현재 실행 중인 세션은 계속 정리합니다: " + exception.getMessage());
        }
        if (starting.get() && !session.creationComplete) {
            return CompletableFuture.completedFuture("평가 취소를 기록했습니다. 진행 중인 Discord 채널 생성이 끝나면 자동 정리됩니다.");
        }
        return finishCancellation(session);
    }

    CompletableFuture<String> finishCancellation(EvaluationSession session) {
        Category category = session.category;
        if (category == null) {
            Guild guild = guildSupplier.get();
            if (guild != null && session.categoryId != null) category = guild.getCategoryById(session.categoryId);
        }
        CompletableFuture<Void> cleanup = deleteEvaluationSpace(category).thenCompose(ignored -> {
            try {
                auth.store().removeEvaluationSession(session.id);
                return CompletableFuture.completedFuture(null);
            } catch (Exception exception) {
                return CompletableFuture.failedFuture(exception);
            }
        });
        return cleanup.thenApply(ignored -> {
            try {
                sessionStore.clear();
                sessionStoreBroken = false;
                sessions.remove(session.id, session);
                return "평가 세션을 취소하고 임시 채널을 정리했습니다.";
            } catch (Exception exception) {
                throw new java.util.concurrent.CompletionException(exception);
            }
        }).exceptionally(error -> {
            plugin.getLogger().warning("평가 취소 후 임시 채널 정리에 실패했습니다. 재시작 시 다시 정리합니다: " + error.getMessage());
            return "평가 취소는 저장됐지만 Discord 채널 정리를 완료하지 못했습니다. 재시작 후 자동으로 다시 정리합니다.";
        });
    }

    private static String channelName(String template, AuthUser user) {
        String value = template.replace("{username}", user.userName()).replace("{uuid}", user.uuid())
                .toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}_-]+", "-")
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

    private static String fillTemplate(String template, Map<String, String> values) {
        String result = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return result;
    }

    private void async(Runnable task) {
        if (plugin.isEnabled()) Scheduler.runAsync(plugin, task);
    }

    void persistSession(EvaluationSession session) {
        EvaluationSessionStore.Snapshot snapshot = new EvaluationSessionStore.Snapshot();
        snapshot.id = session.id;
        snapshot.status = session.status;
        snapshot.categoryId = session.category == null ? session.categoryId : session.category.getId();
        snapshot.resultChannelId = session.resultChannel == null ? session.settings.resultChannelId()
                : session.resultChannel.getId();
        snapshot.creationComplete = session.creationComplete;
        snapshot.resultAnnouncementSent = session.resultAnnouncementSent;
        snapshot.resultIndex = session.resultIndex;
        snapshot.settings = EvaluationSessionStore.SettingsSnapshot.from(session.settings);
        snapshot.registeredUserUuids = session.registered.stream().map(AuthUser::uuid).toList();
        snapshot.participants = session.participants.values().stream()
                .sorted(java.util.Comparator.comparingInt(participant -> participant.index))
                .map(EvaluationParticipant::snapshot).toList();
        try {
            sessionStore.save(snapshot);
            sessionStoreBroken = false;
        } catch (Exception exception) {
            sessionStoreBroken = true;
            plugin.getLogger().severe("평가 세션 저장 실패: " + exception.getMessage());
            throw new IllegalStateException("평가 세션을 저장하지 못했습니다.", exception);
        }
    }
}
