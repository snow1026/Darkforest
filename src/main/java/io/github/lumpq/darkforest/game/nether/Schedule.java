package io.github.lumpq.darkforest.game.nether;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** 엔드 개방 스케줄 (특정 날짜 / 매일 / 매주 / 매월) */
public sealed interface Schedule permits Schedule.Fixed, Schedule.Repeat {

    boolean isOpen(ZonedDateTime now);

    Optional<ZonedDateTime> nextStart(ZonedDateTime now);

    record Fixed(ZonedDateTime start, ZonedDateTime end) implements Schedule {
        @Override
        public boolean isOpen(ZonedDateTime now) {
            return !now.isBefore(start) && now.isBefore(end);
        }

        @Override
        public Optional<ZonedDateTime> nextStart(ZonedDateTime now) {
            return start.isAfter(now) ? Optional.of(start) : Optional.empty();
        }
    }

    enum Type { DAILY, WEEKLY, MONTHLY }

    record Repeat(Type type, DayOfWeek dayOfWeek, int dayOfMonth, LocalTime time, Duration duration, ZoneId zone) implements Schedule {

        private boolean occursOn(LocalDate d) {
            return !switch (type) {
                case DAILY -> true;
                case WEEKLY -> d.getDayOfWeek() == dayOfWeek;
                case MONTHLY -> d.getDayOfMonth() == Math.min(dayOfMonth, d.lengthOfMonth());
            };
        }

        @Override
        public boolean isOpen(ZonedDateTime now) {
            long back = duration.toDays() + 1; // 자정을 넘기는 구간 대비
            for (long i = 0; i <= back; i++) {
                LocalDate d = now.toLocalDate().minusDays(i);
                if (occursOn(d)) continue;
                ZonedDateTime start = d.atTime(time).atZone(zone);
                if (!now.isBefore(start) && now.isBefore(start.plus(duration))) return true;
            }
            return false;
        }

        @Override
        public Optional<ZonedDateTime> nextStart(ZonedDateTime now) {
            for (long i = 0; i <= 400; i++) {
                LocalDate d = now.toLocalDate().plusDays(i);
                if (occursOn(d)) continue;
                ZonedDateTime start = d.atTime(time).atZone(zone);
                if (start.isAfter(now)) return Optional.of(start);
            }
            return Optional.empty();
        }
    }

    /** 비활성(enabled: false)이면 empty, 잘못된 설정이면 예외 */
    static Optional<Schedule> parse(Map<?, ?> m, ZoneId zone) {
        if (m.containsKey("enabled") && !Boolean.parseBoolean(String.valueOf(m.get("enabled")))) {
            return Optional.empty();
        }
        String type = String.valueOf(m.get("type")).toUpperCase(Locale.ROOT);
        return Optional.of(switch (type) {
            case "FIXED" -> {
                var fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                var start = LocalDateTime.parse(String.valueOf(m.get("start")), fmt).atZone(zone);
                var end = LocalDateTime.parse(String.valueOf(m.get("end")), fmt).atZone(zone);
                if (!end.isAfter(start)) throw new IllegalArgumentException("end 가 start 보다 늦어야 합니다");
                yield new Fixed(start, end);
            }
            case "DAILY", "WEEKLY", "MONTHLY" -> new Repeat(
                    Type.valueOf(type),
                    DayOfWeek.valueOf(get(m, "day-of-week", "MONDAY").toUpperCase(Locale.ROOT)),
                    Integer.parseInt(get(m, "day-of-month", "1")),
                    LocalTime.parse(get(m, "time", "00:00:00")),
                    Durations.parse(get(m, "duration", "1h"), Duration.ofHours(1)),
                    zone);
            default -> throw new IllegalArgumentException("알 수 없는 type: " + type);
        });
    }

    private static String get(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }
}
