package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.util.List;

/** Progress and channel state for one reviewer in an evaluation session. */
final class EvaluationParticipant {
    final AuthUser reviewer;
    volatile TextChannel channel;
    final List<AuthUser> targets;
    final int index;
    volatile String channelId;
    volatile int targetIndex;
    volatile int criterionIndex;
    volatile boolean processing;
    volatile boolean completed;
    volatile boolean introductionSent;
    volatile boolean promptReady;

    EvaluationParticipant(AuthUser reviewer, TextChannel channel, List<AuthUser> targets, int index) {
        this.reviewer = reviewer;
        this.channel = channel;
        this.targets = List.copyOf(targets);
        this.index = index;
    }

    synchronized EvaluationSessionStore.ParticipantSnapshot snapshot() {
        EvaluationSessionStore.ParticipantSnapshot snapshot = new EvaluationSessionStore.ParticipantSnapshot();
        snapshot.index = index;
        snapshot.reviewerUuid = reviewer.uuid();
        snapshot.channelId = channel == null ? channelId : channel.getId();
        snapshot.targetUuids = targets.stream().map(AuthUser::uuid).toList();
        snapshot.targetIndex = targetIndex;
        snapshot.criterionIndex = criterionIndex;
        snapshot.completed = completed;
        snapshot.introductionSent = introductionSent;
        snapshot.promptReady = promptReady;
        return snapshot;
    }
}