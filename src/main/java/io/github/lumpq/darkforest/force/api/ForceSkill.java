package io.github.lumpq.darkforest.force.api;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * 특수 능력: 특정 강화 단계(기본: 최대 강화)에서 발동하는 효과. 설정 파일은 force/details/skills/{id}.yml
 * 이벤트가 필요하면 Listener 도 함께 구현하세요. ForceApi.registerSkill 이 자동으로 이벤트를 등록합니다.
 */
public abstract class ForceSkill extends ForceEffect {
    protected ForceSkill(Plugin owner, String id) { super(owner, id); }

    @Override public final String folder() { return "details/skills"; }

    /** level 을 생략하면 아이템의 최대 강화에서 발동 */
    @Override protected int defaultMinLevel() { return -1; }

    /** 엔티티의 메인핸드 아이템에서 이 능력이 활성화돼 있으면 Active, 아니면 null */
    protected final Active mainHand(LivingEntity entity) {
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return null;
        ItemStack item = eq.getItemInMainHand();
        Active a = active(item);
        return a != null && a.binding().allows(EquipmentSlot.HAND, item.getType()) ? a : null;
    }

    /** 투사체 발사 당시 기록된 정보로 활성 여부 판단 (발사 후 아이템을 바꿔도 변하지 않음) */
    protected final Active projectile(Projectile projectile) {
        LaunchInfo info = ForceApi.launchInfo(projectile);
        if (info == null || !info.skills().contains(id())) return null;
        return activeForGroup(info.group(), info.level());
    }

    /** 공격자가 투사체면 투사체 기준, 생명체면 메인핸드 기준 */
    protected final Active attackerActive(Entity damager) {
        if (damager instanceof Projectile p) return projectile(p);
        if (damager instanceof LivingEntity le) return mainHand(le);
        return null;
    }
}
