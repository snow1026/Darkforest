package io.github.lumpq.darkforest.force.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Map;

/**
 * 능력치: 강화 단계에 따라 수치가 증가. 설정 파일은 force/details/{id}.yml
 * attribute 기반이면 AttributeStat 을 그대로 쓰거나 상속하세요.
 */
public abstract class ForceStat extends ForceEffect {
    protected ForceStat(Plugin owner, String id) { super(owner, id); }

    @Override public final String folder() { return "details"; }

    /** 틱 합산 버킷 이름. null 이면 틱 합산에서 제외(이벤트로 처리하는 능력치) */
    public String bucket(Binding binding) { return ""; }

    /** 매 틱 호출: 장비 합산 결과(버킷별 합계, 없으면 0)를 엔티티에 반영 */
    public void apply(LivingEntity entity, Map<String, Double> totals) { }

    /** 투사체 발사 시 호출 (태그 기록용). onLaunch 보다 먼저 호출됨 */
    public void tagProjectile(Projectile projectile, ItemStack weapon) { }

    /** 투사체 발사 직후 호출 (추가 투사체 생성 등) */
    public void onLaunch(LivingEntity shooter, Projectile projectile, ItemStack weapon) { }
}
