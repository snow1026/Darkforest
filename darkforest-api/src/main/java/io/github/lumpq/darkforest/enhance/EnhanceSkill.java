package io.github.lumpq.darkforest.enhance;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 설정된 단계부터 켜지는 특수 능력입니다. 기본값은 최대 단계입니다.
 * 설정은 {@code enhance/skills/<id>.yml}에 있습니다.
 */
public interface EnhanceSkill extends EnhanceEffect {
    @Override
    default String folder() { return "skills"; }

    @Override
    default int defaultMinLevel() { return -1; }

    /** @return 주로 쓰는 손의 아이템에 적용 중인 능력. 없으면 {@code null} */
    default Active mainHand(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return null;
        ItemStack item = equipment.getItemInMainHand();
        Active active = active(item);
        return active != null && active.binding().allows(EquipmentSlot.HAND, item.getType()) ? active : null;
    }

    /** @return 발사 순간 투사체에 기록된 능력. 없으면 {@code null} */
    default Active projectile(Projectile projectile) {
        LaunchInfo info = EnhanceApi.get().launchInfo(projectile);
        if (info == null || !info.skills().contains(id())) return null;
        return activeForGroup(info.group(), info.level());
    }

    /** @return 공격한 투사체 또는 엔티티의 무기에 적용 중인 능력. 없으면 {@code null} */
    default Active attackerActive(Entity damager) {
        if (damager instanceof Projectile projectile) return projectile(projectile);
        if (damager instanceof LivingEntity living) return mainHand(living);
        return null;
    }
}
