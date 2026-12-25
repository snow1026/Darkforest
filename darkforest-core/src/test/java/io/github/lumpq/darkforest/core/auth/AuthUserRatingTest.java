package io.github.lumpq.darkforest.core.auth;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuthUserRatingTest {
    @Test
    void averagesTheLatestSessionOrAllOfThem() {
        String evaluator = UUID.randomUUID().toString();
        AuthUser user = new AuthUser(UUID.randomUUID().toString(), "Steve", "스티브", "", "", null, "", "");
        assertTrue(user.averageRating(true).isEmpty());

        user = user.withEvaluation("first", evaluator, "power", 1, "2026-01-01T00:00:00Z")
                .withEvaluation("second", evaluator, "power", 5, "2026-02-01T00:00:00Z")
                .withEvaluation("second", evaluator, "humor", 4, "2026-02-01T00:01:00Z");
        assertEquals(4.5, user.averageRating(true).orElseThrow(), 1e-9);
        assertEquals(10 / 3.0, user.averageRating(false).orElseThrow(), 1e-9);
    }
}
