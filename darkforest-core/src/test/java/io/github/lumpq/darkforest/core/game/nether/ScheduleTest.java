package io.github.lumpq.darkforest.core.game.nether;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleTest {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Test
    void dailyScheduleOpensOnItsConfiguredDay() {
        Schedule schedule = Schedule.parse(Map.of(
                "type", "DAILY",
                "time", "09:00:00",
                "duration", "2h"), SEOUL).orElseThrow();

        assertFalse(schedule.isOpen(ZonedDateTime.of(2026, 12, 19, 8, 59, 0, 0, SEOUL)));
        assertTrue(schedule.isOpen(ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, SEOUL)));
        assertFalse(schedule.isOpen(ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, SEOUL)));
    }

    @Test
    void dailyScheduleFindsTheNextOpening() {
        Schedule schedule = Schedule.parse(Map.of(
                "type", "DAILY",
                "time", "09:00:00",
                "duration", "2h"), SEOUL).orElseThrow();
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, SEOUL);

        assertEquals(ZonedDateTime.of(2026, 12, 20, 9, 0, 0, 0, SEOUL),
                schedule.nextStart(now).orElseThrow());
    }

    @Test
    void dailyScheduleIncludesTodaysOpeningUntilItStarts() {
        Schedule schedule = Schedule.parse(Map.of(
                "type", "DAILY",
                "time", "09:00:00",
                "duration", "2h"), SEOUL).orElseThrow();

        assertEquals(ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, SEOUL),
                schedule.nextStart(ZonedDateTime.of(2026, 12, 19, 8, 59, 0, 0, SEOUL)).orElseThrow());
        assertEquals(ZonedDateTime.of(2026, 12, 20, 9, 0, 0, 0, SEOUL),
                schedule.nextStart(ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, SEOUL)).orElseThrow());
    }
}