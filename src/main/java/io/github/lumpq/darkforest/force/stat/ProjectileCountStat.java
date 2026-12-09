package io.github.lumpq.darkforest.force.stat;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceStat;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * 투사체 개수 증가 (삼지창/활/쇠뇌). 추가 투사체는 줍기 불가이고 화살/삼지창을 소모하지 않음.
 * 추가 투사체도 발사 정보가 기록되어 피해 증가 등이 똑같이 적용됨.
 */
public final class ProjectileCountStat extends ForceStat {
    private volatile double spread = 6;
    private volatile int maxExtra = 30;

    public ProjectileCountStat(Plugin owner) { super(owner, "projectile-count"); }

    @Override
    protected void onConfigLoad(ConfigurationSection root) {
        spread = root.getDouble("spread-degrees", 6);
        maxExtra = Math.max(0, root.getInt("max-extra", 30));
    }

    @Override public String bucket(Binding binding) { return null; }   // 이벤트로만 처리

    @Override
    public void onLaunch(LivingEntity shooter, Projectile projectile, ItemStack weapon) {
        if (!(projectile instanceof AbstractArrow orig)) return;
        Active a = active(weapon);
        if (a == null) return;
        int n = Math.min(maxExtra, (int) Math.floor(a.value() + 1e-9));
        if (n <= 0) return;

        Vector base = orig.getVelocity();
        for (int i = 1; i <= n; i++) {
            double angle = ((double) (i + 1) / 2) * spread * (i % 2 == 1 ? 1 : -1);
            Vector v = base.clone().rotateAroundY(Math.toRadians(angle));

            // spawnEntity 는 ProjectileLaunchEvent 를 일으키지 않으므로 재귀가 없음
            Entity spawned = orig.getWorld().spawnEntity(orig.getLocation(), orig.getType());
            if (!(spawned instanceof AbstractArrow extra)) {
                spawned.remove();
                continue;
            }
            extra.setShooter(orig.getShooter());
            extra.setVelocity(v);
            extra.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            extra.setDamage(orig.getDamage());
            extra.setCritical(orig.isCritical());
            extra.setFireTicks(orig.getFireTicks());
            if (extra instanceof Trident et) {
                et.setItemStack(new ItemStack(Material.TRIDENT));   // 충성 등으로 되돌아와 복제되는 것 방지
            }
            ForceApi.tagLaunch(extra, weapon, true);
        }
    }
}
