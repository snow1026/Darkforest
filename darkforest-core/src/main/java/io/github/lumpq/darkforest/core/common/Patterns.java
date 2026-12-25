package io.github.lumpq.darkforest.core.common;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 재질 이름 패턴: * 는 임의 문자열 (예: "*_SWORD", "WOODEN_*") */
public final class Patterns {
    private Patterns() {}

    public static Pattern glob(String s) {
        String regex = Arrays.stream(s.trim().toUpperCase(Locale.ROOT).split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*"));
        return Pattern.compile(regex);
    }

    public static boolean any(List<Pattern> patterns, String name) {
        String normalizedName = name.toUpperCase(Locale.ROOT);
        for (Pattern p : patterns) if (p.matcher(normalizedName).matches()) return true;
        return false;
    }
}
