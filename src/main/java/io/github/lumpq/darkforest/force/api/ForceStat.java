package io.github.lumpq.darkforest.force.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/**
 * 능력치: 강화 단계에 따라 수치가 증가. 설정 파일은 force/attributes/{id}.yml
 * attribute 기반이면 AttributeStat 을 그대로 쓰거나 상속하세요.
 */
public abstract class ForceStat extends ForceEffect {
    protected ForceStat(Plugin owner, String id) { super(owner, id); }

    @Override public final String folder() { return "attributes"; }

    /** 틱 합산 버킷 이름. null 이면 틱 합산에서 제외(이벤트로 처리하는 능력치) */
    public String bucket(Binding binding) { return ""; }

    /** 매 틱 호출: 장비 합산 결과(버킷별 합계, 없으면 0)를 엔티티에 반영 */
    public void apply(LivingEntity entity, Map<String, Double> totals) { }

    /** 투사체 발사 시 호출 (태그 기록용). onLaunch 보다 먼저 호출됨 */
    public void tagProjectile(Projectile projectile, ItemStack weapon) { }

    /** 투사체 발사 직후 호출 (추가 투사체 생성 등) */
    public void onLaunch(LivingEntity shooter, Projectile projectile, ItemStack weapon) { }

    /**
     * 이 능력치가 활성화됐을 때 "attribute 처럼" 제공하는 수치 기여분. lore.stats.mode: minecraft 일 때
     * 바닐라 속성 툴팁처럼 합계를 계산하는 데 쓰입니다. attribute 와 무관한 능력치(예: 투사체 개수)는
     * 빈 목록을 반환하면 되고, 그 능력치는 일반 줄로 표시됩니다.
     */
    public List<AttributeMod> vanillaMods(Active active) { return List.of(); }
}

