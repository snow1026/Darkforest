package io.github.lumpq.darkforest.core.admin;

import java.util.ArrayList;
import java.util.List;

/** 긴 글을 표지판에 들어가는 크기로 나누고 다시 합칩니다. */
final class SignText {
    /** 표지판 한 줄의 폭은 90픽셀 */
    private static final int WIDTH = 88;
    static final int LINES = 4;

    private SignText() {}

    private static int width(int character) { return character < 0x80 ? 6 : 9; }

    /** 줄바꿈은 \n 두 글자로 보여 줌 */
    static String encode(String text) { return text.replace("\r", "").replace("\n", "\\n"); }
    static String decode(String text) { return text.replace("\\n", "\n"); }

    /** 줄 폭에 맞게 자름. 앞뒤 공백이 사라지지 않도록 되도록 공백이 아닌 곳에서 자르고, 자른 줄을 이으면 원래 글이 됨 */
    static List<String> lines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = start;
            for (int used = 0; end < text.length(); ) {
                int character = text.codePointAt(end);
                used += width(character);
                if (used > WIDTH) break;
                end += Character.charCount(character);
            }
            int cut = end;
            while (end < text.length() && cut > start + 1 && (text.charAt(cut) == ' ' || text.charAt(cut - 1) == ' ' || text.charAt(cut - 1) == '\\'
                    || Character.isLowSurrogate(text.charAt(cut)))) cut--;
            if (cut > start + 1) end = cut;
            lines.add(text.substring(start, end));
            start = end;
        }
        return lines;
    }

    /** 표지판 하나에 들어가는 조각들 */
    static List<String> parts(String text) {
        List<String> lines = lines(text);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += LINES) parts.add(String.join("", lines.subList(i, Math.min(lines.size(), i + LINES))));
        return parts;
    }
}
