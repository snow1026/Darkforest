package io.github.lumpq.darkforest.core.game;

import io.github.lumpq.darkforest.core.game.nether.Schedule;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ServerHoursTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private static Schedule schedule(Map<String, Object> values) { return Schedule.parse(values, ZONE).orElseThrow(); }
    private static ZonedDateTime at(int day, int hour) { return ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, ZONE); }

    @Test
    void weekendOpensForTwoDays() { // 2026-12-26은 토요일
        List<Schedule> weekend = List.of(schedule(Map.of("type", "WEEKLY", "day-of-week", "SATURDAY", "time", "00:00:00", "duration", "2d")));
        assertFalse(ServerHours.open(weekend, at(25, 23)));
        assertTrue(ServerHours.open(weekend, at(26, 0)));
        assertTrue(ServerHours.open(weekend, at(27, 23)));
        assertFalse(ServerHours.open(weekend, at(28, 0)));
        assertEquals(Optional.of(at(28, 0)), ServerHours.closing(weekend, at(26, 12)));
        assertEquals(Optional.empty(), ServerHours.closing(weekend, at(25, 12)));
    }

    @Test
    void joinedSchedulesCloseAtTheLastEnd() {
        List<Schedule> hours = List.of(schedule(Map.of("type", "DAILY", "time", "10:00:00", "duration", "4h")), schedule(Map.of("type", "DAILY", "time", "14:00:00", "duration", "3h")));
        assertEquals(Optional.of(at(20, 17)), ServerHours.closing(hours, at(20, 11)));
        assertTrue(ServerHours.open(List.of(), at(20, 3)), "일정이 없으면 항상 열림");
        assertEquals(Optional.empty(), ServerHours.closing(List.of(schedule(Map.of("type", "DAILY", "time", "00:00:00", "duration", "1d"))), at(20, 3)), "끊기지 않는 일정");
    }
}
