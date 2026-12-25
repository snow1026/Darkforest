package io.github.lumpq.darkforest.core.enhance.engine;

import io.github.lumpq.darkforest.core.enhance.EnhanceApiImpl;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

/** 활/쇠뇌/삼지창 발사 순간의 강화 정보를 투사체에 기록 */
public final class ProjectileTagListener implements Listener {
    private final EnhanceApiImpl enhanceApi;

    public ProjectileTagListener(EnhanceApiImpl enhanceApi) {
        this.enhanceApi = enhanceApi;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow arrow)) return;
        if (!(arrow.getShooter() instanceof LivingEntity shooter)) return;
        ItemStack weapon = weaponOf(arrow, shooter);
        if (weapon == null) return;
        enhanceApi.handleLaunch(arrow, shooter, weapon);
    }

    private static ItemStack weaponOf(AbstractArrow arrow, LivingEntity shooter) {
        if (arrow instanceof Trident t) return ItemUtil.tridentItem(t);
        EntityEquipment eq = shooter.getEquipment();
        if (eq == null) return null;
        ItemStack main = eq.getItemInMainHand();
        if (isRanged(main)) return main;
        ItemStack off = eq.getItemInOffHand();
        return isRanged(off) ? off : null;
    }

    private static boolean isRanged(ItemStack it) {
        return it != null && (it.getType() == Material.BOW || it.getType() == Material.CROSSBOW);
    }
}
