package io.github.lumpq.darkforest.core.util;

import org.bukkit.GameRule;

/**
 * 게임룰을 필드 이름으로 찾습니다. 1.21.11에서 이름이 바뀌고 GameRule이 인터페이스가 되어 직접 참조할 수 없습니다.
 */
public final class GameRules {
    private GameRules() {}

    /** @return 참/거짓 게임룰. 이 서버에 없으면 null */
    @SuppressWarnings("unchecked")
    public static GameRule<Boolean> find(String... fieldNames) {
        for (String name : fieldNames) {
            try {
                Object rule = GameRule.class.getField(name).get(null);
                if (GameRule.class.getMethod("getType").invoke(rule) == Boolean.class) return (GameRule<Boolean>) rule;
            } catch (ReflectiveOperationException | LinkageError ignored) { }
        }
        return null;
    }
}
