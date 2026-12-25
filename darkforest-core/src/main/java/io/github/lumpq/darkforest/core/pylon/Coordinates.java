package io.github.lumpq.darkforest.core.pylon;

import java.util.List;

/** 좌표를 숨기는 서버에서 메시지와 설명의 좌표 부분을 지웁니다. 문구를 고치지 않아도 스위치만으로 켜고 끌 수 있습니다. */
final class Coordinates {
    private static final String LOCATION = "<location>";

    private Coordinates() {}

    /** 괄호나 쉼표처럼 좌표와 함께 적힌 부분까지 지움. 좌표가 없는 문구는 그대로 */
    static String hide(String template) {
        String text = template.replace("y=<height>", "<level>").replace("<height>", "<level>");
        if (!text.contains(LOCATION)) return text;
        return text.replaceAll(" *(?:<[a-z_#0-9:]+>)?\\(" + LOCATION + "\\)", "").replaceAll(LOCATION + " *, *", "").replaceAll(" *, *" + LOCATION, "").replace(LOCATION, "").stripTrailing();
    }

    /** 설명에서 token이 들어간 줄을 뺌 */
    static List<String> without(List<String> lore, String token) { return lore.stream().filter(line -> !line.contains(token)).toList(); }
}
