package io.github.lumpq.darkforest.force.api;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** "*_ORE" 같은 와일드카드 패턴 (대소문자 무시) */
public final class Globs {
    private Globs() {}

    public static Pattern compile(String glob) {
        String[] parts = glob.trim().toUpperCase(Locale.ROOT).split("\\*", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(".*");
            sb.append(Pattern.quote(parts[i]));
        }
        return Pattern.compile(sb.toString());
    }

    public static boolean matches(List<Pattern> patterns, String name) {
        String n = name.toUpperCase(Locale.ROOT);
        for (Pattern p : patterns) if (p.matcher(n).matches()) return true;
        return false;
    }
}
