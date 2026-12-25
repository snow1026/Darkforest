package io.github.lumpq.darkforest.enhance;

import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Set;

/** 등록된 {@link EnhanceEffect}에 서버 설정을 적용한 상태입니다. {@link EnhanceApi#state(EnhanceEffect)}로 조회합니다. */
public interface EffectState {
    /** @return {@code registry.yml}에서 켜져 있으면 {@code true} */
    boolean enabled();

    /** @return 설정된 강화 그룹 이름 */
    Set<String> groups();

    /** @return 그룹 설정. 없으면 {@code *} 설정, 그것도 없으면 {@code null} */
    Binding bindingFor(String group);

    /** @return 아이템에 적용 중인 효과. 적용되지 않으면 {@code null} */
    Active active(ItemStack item);

    /** @return 그룹과 강화 단계에서 적용되는 효과. 적용되지 않으면 {@code null} */
    Active active(EnhanceRule rule, int level);

    /** @return 그룹 이름과 강화 단계에서 적용되는 효과. 적용되지 않으면 {@code null} */
    Active activeForGroup(String group, int level);

    /** @return 올바른 위치에 장착한 장비에서 적용 중인 효과 */
    List<Active> activeOn(LivingEntity entity);
}
