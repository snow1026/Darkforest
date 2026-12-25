package io.github.lumpq.darkforest.core.text;

import io.github.lumpq.snowlib.text.Tags;

import java.util.List;
import java.util.function.Function;

/** MiniMessage 템플릿의 {@code <이름>}을 바꿀 값입니다. */
@FunctionalInterface
public interface Var {
    /** @return 바꿀 MiniMessage. 이 값이 담당하는 태그가 아니면 {@code null} */
    String resolve(Tags.Tag tag);

    /** 그대로 표시할 값. 태그와 PlaceholderAPI 치환자로 해석되지 않음 */
    static Var text(String name, Object value) {
        String escaped = Mini.escape(String.valueOf(value));
        return tag -> tag.name().equalsIgnoreCase(name) ? escaped : null;
    }

    /** 이미 완성된 MiniMessage */
    static Var mini(String name, String value) {
        return tag -> tag.name().equalsIgnoreCase(name) ? value : null;
    }

    /** {@code <이름:인자>}처럼 인자를 받는 태그 */
    static Var tag(String name, Function<List<String>, String> resolver) {
        return tag -> tag.name().equalsIgnoreCase(name) ? resolver.apply(tag.args()) : null;
    }

    /** 앞에 있는 값이 우선 */
    static Var all(List<Var> vars) {
        List<Var> copy = List.copyOf(vars);
        return tag -> {
            for (Var var : copy) {
                String value = var.resolve(tag);
                if (value != null) return value;
            }
            return null;
        };
    }

    static Var all(Var... vars) { return all(List.of(vars)); }
}
