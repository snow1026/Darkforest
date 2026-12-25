package io.github.lumpq.darkforest.core.game.nether;

import java.time.Duration;
import java.util.regex.Pattern;

/** "1d2h30m10s" 형식 파서 */
public final class Durations {
    private static final Pattern UNIT = Pattern.compile("(\\d+)\\s*([dhmsDHMS])");

    private Durations() {}

    public static Duration parse(String text, Duration fallback) {
        if (text == null || text.isBlank()) return fallback;
        String s = text.trim();
        if (s.chars().allMatch(Character::isDigit)) return Duration.ofSeconds(Long.parseLong(s));
        var m = UNIT.matcher(s);
        long seconds = 0;
        boolean any = false;
        while (m.find()) {
            any = true;
            long n = Long.parseLong(m.group(1));
            seconds += n * switch (Character.toLowerCase(m.group(2).charAt(0))) {
                case 'd' -> 86_400L;
                case 'h' -> 3_600L;
                case 'm' -> 60L;
                default -> 1L;
            };
        }
        return any ? Duration.ofSeconds(seconds) : fallback;
    }

    public static String format(Duration d) {
        long s = d.toSeconds();
        if (s <= 0) return "0초";
        var sb = new StringBuilder();
        if (s >= 86_400) { sb.append(s / 86_400).append("일 "); s %= 86_400; }
        if (s >= 3_600) { sb.append(s / 3_600).append("시간 "); s %= 3_600; }
        if (s >= 60) { sb.append(s / 60).append("분 "); s %= 60; }
        if (s > 0) sb.append(s).append("초");
        return sb.toString().trim();
    }
}
