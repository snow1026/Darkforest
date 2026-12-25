package io.github.lumpq.darkforest.core.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Durable state for the single active Discord evaluation session. */
final class EvaluationSessionStore {
    private static final int VERSION = 1;

    static final class Snapshot {
        int version = VERSION;
        String id;
        String status = "ACTIVE";
        String categoryId;
        String resultChannelId;
        boolean creationComplete;
        boolean resultAnnouncementSent;
        int resultIndex;
        SettingsSnapshot settings;
        List<String> registeredUserUuids = new ArrayList<>();
        List<ParticipantSnapshot> participants = new ArrayList<>();
    }

    static final class SettingsSnapshot {
        boolean enabled;
        String commandName;
        String cancelCommandName;
        String categoryName;
        String channelName;
        String resultChannelId;
        String introduction;
        String targetTitle;
        String targetDescription;
        String question;
        String button;
        String completed;
        String noTargets;
        String saved;
        String resultsCompleted;
        String resultScore;
        String resultUnrated;
        List<CriterionSnapshot> criteria = new ArrayList<>();

        static SettingsSnapshot from(EvaluationSettings settings) {
            SettingsSnapshot snapshot = new SettingsSnapshot();
            snapshot.enabled = settings.enabled();
            snapshot.commandName = settings.commandName();
            snapshot.cancelCommandName = settings.cancelCommandName();
            snapshot.categoryName = settings.categoryName();
            snapshot.channelName = settings.channelName();
            snapshot.resultChannelId = settings.resultChannelId();
            snapshot.introduction = settings.introduction();
            snapshot.targetTitle = settings.targetTitle();
            snapshot.targetDescription = settings.targetDescription();
            snapshot.question = settings.question();
            snapshot.button = settings.button();
            snapshot.completed = settings.completed();
            snapshot.noTargets = settings.noTargets();
            snapshot.saved = settings.saved();
            snapshot.resultsCompleted = settings.resultsCompleted();
            snapshot.resultScore = settings.resultScore();
            snapshot.resultUnrated = settings.resultUnrated();
            snapshot.criteria = settings.criteria().stream()
                    .map(criterion -> new CriterionSnapshot(criterion.key(), criterion.name())).toList();
            return snapshot;
        }

        EvaluationSettings toSettings() {
            return new EvaluationSettings(enabled, value(commandName, "평가시작"), value(cancelCommandName, "평가취소"),
                    value(categoryName, "유저평가"), value(channelName, "유저평가-{username}"),
                    value(resultChannelId, ""), value(introduction, ""), value(targetTitle, "{targetName}"),
                    value(targetDescription, ""), value(question, ""), value(button, "⭐ {score}점"),
                    value(completed, ""), value(noTargets, ""), value(saved, ""),
                    value(resultsCompleted, ""), value(resultScore, "{criterion} : 별{score}개"),
                    value(resultUnrated, "{criterion} : 평가 없음"),
                    criteria == null ? List.of() : criteria.stream()
                            .map(criterion -> new EvaluationSettings.Criterion(criterion.key, criterion.name)).toList());
        }
    }

    static final class CriterionSnapshot {
        String key;
        String name;

        CriterionSnapshot() {}

        CriterionSnapshot(String key, String name) {
            this.key = key;
            this.name = name;
        }
    }

    static final class ParticipantSnapshot {
        int index;
        String reviewerUuid;
        String channelId;
        List<String> targetUuids = new ArrayList<>();
        int targetIndex;
        int criterionIndex;
        boolean completed;
        boolean introductionSent;
        boolean promptReady;
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path file;
    EvaluationSessionStore(Path dataFolder) {
        this.file = dataFolder.resolve("evaluation").resolve("session.json");
    }

    synchronized Snapshot load() throws IOException {
        if (!Files.exists(file)) return null;
        try {
            Snapshot snapshot = gson.fromJson(Files.readString(file, StandardCharsets.UTF_8), Snapshot.class);
            validate(snapshot);
            return snapshot;
        } catch (Exception exception) {
            throw new IOException("평가 세션 파일을 읽을 수 없습니다: " + exception.getMessage(), exception);
        }
    }

    synchronized void save(Snapshot snapshot) throws IOException {
        validate(snapshot);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, gson.toJson(snapshot), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    synchronized void clear() throws IOException {
        Files.deleteIfExists(file);
    }

    Path file() {
        return file;
    }

    private static void validate(Snapshot snapshot) throws IOException {
        if (snapshot == null || snapshot.version != VERSION || snapshot.id == null
                || !snapshot.id.matches("[a-f0-9]{32}") || snapshot.settings == null
                || snapshot.registeredUserUuids == null || snapshot.participants == null
                || !List.of("ACTIVE", "FINALIZING", "CANCELLED").contains(snapshot.status)) {
            throw new IOException("평가 세션 파일의 형식이 올바르지 않습니다.");
        }
        if (snapshot.settings.criteria == null || snapshot.settings.criteria.isEmpty()
                || snapshot.registeredUserUuids.stream().anyMatch(uuid -> !isUuid(uuid))) {
            throw new IOException("평가 세션 참가자 또는 항목이 올바르지 않습니다.");
        }
        for (CriterionSnapshot criterion : snapshot.settings.criteria) {
            if (criterion == null || criterion.key == null || criterion.name == null) {
                throw new IOException("평가 항목 설정이 올바르지 않습니다.");
            }
        }
        if (snapshot.resultIndex < 0 || snapshot.resultIndex > snapshot.registeredUserUuids.size()) {
            throw new IOException("평가 결과 진행 위치가 올바르지 않습니다.");
        }
        for (ParticipantSnapshot participant : snapshot.participants) {
            if (participant == null || participant.index < 0 || participant.reviewerUuid == null
                    || participant.targetUuids == null || participant.targetIndex < 0 || participant.criterionIndex < 0) {
                throw new IOException("평가 참가자 상태가 올바르지 않습니다.");
            }
            if (!isUuid(participant.reviewerUuid) || participant.targetUuids.stream().anyMatch(uuid -> !isUuid(uuid))
                    || participant.targetIndex > participant.targetUuids.size()
                    || participant.criterionIndex >= snapshot.settings.criteria.size()) {
                throw new IOException("평가 참가자 진행 값이 올바르지 않습니다.");
            }
        }
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private static boolean isUuid(String value) {
        if (value == null) return false;
        try {
            java.util.UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static String value(String value, String fallback) {
        return value == null ? fallback : value;
    }
}
