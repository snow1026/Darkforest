package io.github.lumpq.darkforest.enhance.lore;

import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.EnhanceRule;
import org.bukkit.inventory.ItemStack;

/**
 * 효과의 lore를 만들 때 전달되는 정보입니다.
 *
 * @param rule 아이템의 강화 그룹
 * @param level 현재 강화 단계
 * @param max 최대 강화 단계
 * @param item 표시할 아이템
 * @param effect 표시할 효과
 * @param binding 그룹에 적용된 설정
 * @param active 적용 중인 효과. 아직 해금되지 않았으면 {@code null}
 */
public record LoreContext(EnhanceRule rule, int level, int max, ItemStack item, EnhanceEffect effect, Binding binding, Active active) {
    /** @return 아직 해금되지 않았으면 {@code true} */
    public boolean locked() { return active == null; }

    /** @return 해금되는 강화 단계 */
    public int required() { return binding.minLevelFor(max); }

    /** @return lore 설정 */
    public LoreSpec spec() { return binding.lore(); }

    /** @return 배율을 적용하지 않은 수치. 해금 전이면 해금 단계의 수치 */
    public double rawValue() {
        if (active != null) return active.value();
        return binding.curve().at(Math.max(1, required()), max);
    }

    /** @return 표시 배율을 적용한 수치 */
    public double value() { return rawValue() * spec().scaleOrOne(); }
}
