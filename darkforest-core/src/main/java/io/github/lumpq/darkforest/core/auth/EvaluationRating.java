package io.github.lumpq.darkforest.core.auth;

import java.util.LinkedHashMap;
import java.util.Map;

public record EvaluationRating(String sessionId, String evaluatorUuid, Map<String, Integer> scores, String updatedAt) {
    public EvaluationRating {
        scores = scores == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(scores));
    }
}