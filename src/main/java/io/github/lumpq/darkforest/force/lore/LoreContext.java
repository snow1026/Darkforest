package io.github.lumpq.darkforest.force.lore;

import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.ForceEffect;
import org.bukkit.inventory.ItemStack;

/** lore 한 줄을 만들 때 쓰는 정보. active 가 null 이면 아직 해금되지 않은 상태(locked) */
public record LoreContext(ForceConfig.Rule rule, int level, int max, ItemStack item,
                          ForceEffect effect, Binding binding, Active active) {

    public boolean locked() { return active == null; }

    /** 이 효과가 발동하는 강화 단계 */
    public int required() { return binding.minLevelFor(max); }

    public LoreSpec spec() { return binding.lore(); }

    /** 표시 배율(scale)을 적용하기 전 값 */
    public double rawValue() {
        if (active != null) return active.value();
        return binding.curve().at(Math.max(1, required()), max);
    }

    /** 표시용 값 (scale 적용) */
    public double value() { return rawValue() * spec().scaleOrOne(); }
}
