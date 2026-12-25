package io.github.lumpq.darkforest.core.text;

import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.snowlib.text.Tags;

/** MiniMessage 문자열 도구입니다. core의 모든 표시 문자열은 이 형식이며, 보낼 때 SnowText가 플랫폼에 맞게 변환합니다. */
public final class Mini {
    private Mini() {}

    /** 템플릿의 태그를 값으로 바꿈. 값이 없는 태그는 색이나 장식 태그로 남음 */
    public static String mm(String template, Var... vars) {
        if (vars.length == 0) return template;
        Var all = vars.length == 1 ? vars[0] : Var.all(vars);
        return Tags.replace(template, all::resolve);
    }

    /**
     * 외부에서 들어온 문자열을 글자 그대로 표시하게 함.
     * 플레이어가 아이템 이름에 적은 %player_ip% 같은 치환자가 실행되지 않도록 %도 분리함
     */
    public static String escape(String value) {
        return guard(SnowText.escape(value));
    }

    /** 완성된 MiniMessage 안의 PlaceholderAPI 치환자를 막음 */
    public static String guard(String mini) {
        return mini.indexOf('%') < 0 ? mini : mini.replace("%", "%<!obf>");
    }

    public static String plain(String mini) { return SnowText.of(mini).plain(); }

    public static String red(String text) { return "<red>" + escape(text); }
    public static String green(String text) { return "<green>" + escape(text); }
    public static String gray(String text) { return "<gray>" + escape(text); }
    public static String yellow(String text) { return "<yellow>" + escape(text); }
}
