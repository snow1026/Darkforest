package io.github.lumpq.darkforest.enhance;

import org.bukkit.Material;

/** {@code items.yml}에 정의된 강화 아이템 그룹입니다. */
public interface EnhanceRule {
    /** @return 그룹 이름 */
    String name();

    /** @return 이 그룹의 최대 강화 단계 */
    int maxLevel();

    /** @return 재질이 이 그룹에 속하면 {@code true} */
    boolean matches(Material material);
}
