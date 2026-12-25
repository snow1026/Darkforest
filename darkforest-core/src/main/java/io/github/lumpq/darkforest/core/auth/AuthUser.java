package io.github.lumpq.darkforest.core.auth;

import java.util.*;

/** info/user/<uuid>.json 에 저장되는 등록 정보와 평가 결과 */
public record AuthUser(
        String uuid,
        String minecraftName,
        String userName,
        String discordId,
        String discordName,
        String previousNickname,
        String registeredAt,
        String registeredBy,
        List<EvaluationRating> evaluations,
        Map<String, Map<String, Double>> evaluationAverages
) {
    public AuthUser {
        discordId = discordId == null ? "" : discordId;
        discordName = discordName == null ? "" : discordName;
        evaluations = evaluations == null ? List.of() : List.copyOf(evaluations);
        Map<String, Map<String, Double>> averages = new LinkedHashMap<>();
        if (evaluationAverages != null) {
            evaluationAverages.forEach((session, values) -> {
                if (session != null && values != null) averages.put(session, Map.copyOf(values));
            });
        }
        evaluationAverages = Map.copyOf(averages);
    }

    public AuthUser(String uuid, String minecraftName, String userName, String discordId, String discordName,
                    String previousNickname, String registeredAt, String registeredBy) {
        this(uuid, minecraftName, userName, discordId, discordName, previousNickname, registeredAt, registeredBy,
                List.of(), Map.of());
    }

    public UUID uniqueId() {
        return UUID.fromString(uuid);
    }

    /**
     * 받은 평가의 평균 별점입니다.
     *
     * @param latest 가장 최근 평가만 사용. false면 모든 평가의 평균
     */
    public OptionalDouble averageRating(boolean latest) {
        String session = !latest ? null : evaluations.stream().filter(rating -> rating.updatedAt() != null)
                .max(Comparator.comparing(EvaluationRating::updatedAt)).map(EvaluationRating::sessionId).orElse(null);
        return evaluationAverages.entrySet().stream().filter(entry -> session == null || entry.getKey().equals(session))
                .flatMap(entry -> entry.getValue().values().stream()).mapToDouble(Double::doubleValue).average();
    }

    public AuthUser withMinecraftName(String name) {
        return new AuthUser(uuid, name, userName, discordId, discordName, previousNickname, registeredAt, registeredBy,
                evaluations, evaluationAverages);
    }

    public AuthUser withEvaluation(String sessionId, String evaluatorUuid, String criterion, int score, String updatedAt) {
        List<EvaluationRating> updated = new ArrayList<>(evaluations);
        Map<String, Integer> scores = new LinkedHashMap<>();
        int existing = -1;
        for (int i = 0; i < updated.size(); i++) {
            EvaluationRating rating = updated.get(i);
            if (rating.sessionId().equals(sessionId) && rating.evaluatorUuid().equals(evaluatorUuid)) {
                scores.putAll(rating.scores());
                existing = i;
                break;
            }
        }
        scores.put(criterion, score);
        EvaluationRating rating = new EvaluationRating(sessionId, evaluatorUuid, scores, updatedAt);
        if (existing < 0) updated.add(rating);
        else updated.set(existing, rating);

        Map<String, Double> averages = new LinkedHashMap<>();
        Map<String, Integer> totals = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (EvaluationRating saved : updated) {
            if (!saved.sessionId().equals(sessionId)) continue;
            saved.scores().forEach((key, value) -> {
                totals.merge(key, value, Integer::sum);
                counts.merge(key, 1, Integer::sum);
            });
        }
        totals.forEach((key, total) -> averages.put(key, (double) total / counts.get(key)));
        Map<String, Map<String, Double>> allAverages = new LinkedHashMap<>(evaluationAverages);
        allAverages.put(sessionId, averages);
        return new AuthUser(uuid, minecraftName, userName, discordId, discordName, previousNickname, registeredAt,
                registeredBy, updated, allAverages);
    }

    public AuthUser withoutEvaluationSession(String sessionId) {
        List<EvaluationRating> updated = evaluations.stream()
                .filter(rating -> !rating.sessionId().equals(sessionId)).toList();
        if (updated.size() == evaluations.size()) return this;

        Map<String, Map<String, Double>> averages = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> totals = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
        for (EvaluationRating rating : updated) {
            rating.scores().forEach((criterion, score) -> {
                totals.computeIfAbsent(rating.sessionId(), ignored -> new LinkedHashMap<>())
                        .merge(criterion, score, Integer::sum);
                counts.computeIfAbsent(rating.sessionId(), ignored -> new LinkedHashMap<>())
                        .merge(criterion, 1, Integer::sum);
            });
        }
        totals.forEach((session, sessionTotals) -> {
            Map<String, Double> sessionAverages = new LinkedHashMap<>();
            sessionTotals.forEach((criterion, total) -> sessionAverages.put(criterion,
                    (double) total / counts.get(session).get(criterion)));
            averages.put(session, sessionAverages);
        });
        return new AuthUser(uuid, minecraftName, userName, discordId, discordName, previousNickname, registeredAt,
                registeredBy, updated, averages);
    }
}
