package io.github.lumpq.darkforest.enhance;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/** 강화 단계가 오를수록 수치가 누적되는 능력치입니다. 설정은 {@code enhance/attributes/<id>.yml}에 있습니다. */
public interface EnhanceStat extends EnhanceEffect {
    @Override
    default String folder() { return "attributes"; }

    /**
     * 장비 검사에서 수치를 합산할 묶음 이름입니다.
     *
     * @return 묶음 이름. 합산하지 않고 이벤트로만 처리하면 {@code null}
     */
    default String bucket(Binding binding) { return ""; }

    /** 합산된 수치를 엔티티에 적용합니다. 장비를 모두 벗었을 때도 빈 합계로 호출됩니다. */
    default void apply(LivingEntity entity, Map<String, Double> totals) {}

    /** 발사 순간의 수치를 투사체에 기록합니다. */
    default void tagProjectile(Projectile projectile, ItemStack weapon) {}

    /** 강화된 무기로 투사체를 발사했을 때 호출됩니다. */
    default void onLaunch(LivingEntity shooter, Projectile projectile, ItemStack weapon) {}

    /** @return 바닐라 속성 툴팁 형식으로 표시할 항목. 표현할 수 없으면 빈 목록 */
    default List<AttributeMod> vanillaMods(Active active) { return List.of(); }
}
