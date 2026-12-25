package io.github.lumpq.darkforest.platform.spigot;

import io.github.lumpq.snowlib.text.SnowText;

/** Bukkit의 § 문자열을 MiniMessage로 바꿉니다. SnowLib의 LegacyColors와 달리 글자로 쓴 {@code &}는 그대로 둡니다. */
final class LegacyMini {
    private static final String[] COLORS = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple",
            "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};

    private LegacyMini() {}

    static String convert(String text) {
        StringBuilder out = new StringBuilder();
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '§' || i + 1 >= text.length()) {
                plain.append(c);
                continue;
            }
            out.append(SnowText.escape(plain.toString()));
            plain.setLength(0);
            char code = Character.toLowerCase(text.charAt(++i));
            String hex = code == 'x' ? hex(text, i + 1) : null;
            if (hex != null) {
                out.append("<reset><#").append(hex).append('>');
                i += 12;
            } else if (Character.digit(code, 16) >= 0) {
                out.append("<reset><").append(COLORS[Character.digit(code, 16)]).append('>'); // 색은 앞의 장식을 초기화함
            } else {
                out.append(switch (code) {
                    case 'k' -> "<obf>";
                    case 'l' -> "<b>";
                    case 'm' -> "<st>";
                    case 'n' -> "<u>";
                    case 'o' -> "<i>";
                    case 'r' -> "<reset>";
                    default -> "";
                });
            }
        }
        return out.append(SnowText.escape(plain.toString())).toString();
    }

    /** §x 뒤의 §R§R§G§G§B§B */
    private static String hex(String text, int start) {
        if (start + 12 > text.length()) return null;
        StringBuilder hex = new StringBuilder(6);
        for (int i = start; i < start + 12; i += 2) {
            if (text.charAt(i) != '§' || Character.digit(text.charAt(i + 1), 16) < 0) return null;
            hex.append(text.charAt(i + 1));
        }
        return hex.toString();
    }
}
