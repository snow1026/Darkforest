package io.github.lumpq.darkforest.core.auth;

import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Durable state for one active evaluation and its progress. */
final class EvaluationSession {
    final String id;
    final EvaluationSettings settings;
    final List<AuthUser> registered;
    final TextChannel resultChannel;
    final Map<Integer, EvaluationParticipant> participants = new ConcurrentHashMap<>();
    final AtomicBoolean finalizing = new AtomicBoolean();
    volatile boolean creationComplete;
    volatile String status = "ACTIVE";
    volatile Category category;
    volatile String categoryId;
    volatile boolean resultAnnouncementSent;
    volatile int resultIndex;
    private final EvaluationService service;

    EvaluationSession(EvaluationService service, String id, EvaluationSettings settings,
                      List<AuthUser> registered, TextChannel resultChannel) {
        this.service = service;
        this.id = id;
        this.settings = settings;
        this.registered = List.copyOf(registered);
        this.resultChannel = resultChannel;
    }

    EvaluationSession(EvaluationService service, EvaluationSessionStore.Snapshot snapshot,
                      List<AuthUser> registered, TextChannel resultChannel) {
        this.service = service;
        this.id = snapshot.id;
        this.settings = snapshot.settings.toSettings();
        this.registered = List.copyOf(registered);
        this.resultChannel = resultChannel;
        this.status = snapshot.status;
        this.categoryId = snapshot.categoryId;
        this.creationComplete = snapshot.creationComplete;
        this.resultAnnouncementSent = snapshot.resultAnnouncementSent;
        this.resultIndex = snapshot.resultIndex;
    }

    synchronized void persist() {
        service.persistSession(this);
    }

    boolean cancelled() {
        return status.equals("CANCELLED");
    }

    void participantCompleted() {
        if (creationComplete && !participants.isEmpty()
                && participants.values().stream().allMatch(participant -> participant.completed) && !cancelled()) {
            service.publishEvaluationResults(this);
        }
    }

    void abort() {
        status = "CANCELLED";
        try {
            persist();
        } catch (RuntimeException ignored) {
            // Preserve the best available state and still attempt to remove the temporary channels.
        }
        service.finishCancellation(this);
    }
}
