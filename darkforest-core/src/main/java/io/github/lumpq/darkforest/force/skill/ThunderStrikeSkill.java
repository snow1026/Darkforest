package io.github.lumpq.darkforest.force.skill;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.LaunchInfo;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.plugin.Plugin;
import io.github.lumpq.darkforest.platform.PlatformScheduler;

/** 번개 일격: 투사체가 적중한 곳에 번개 연출(불/피해 없음) + 적중한 생명체에게 추가 피해 */
public final class ThunderStrikeSkill extends ForceSkill implements Listener {
    private record Settings(double damage, boolean includeExtra) {}

    public ThunderStrikeSkill(Plugin plugin) { super(plugin, "thunder-strike"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) {
        return new Settings(e.getDouble("damage", 6), e.getBoolean("include-extra", false));
    }

    @EventHandler(ignoreCancelled = true)
    public void onHit(ProjectileHitEvent e) {
        Projectile proj = e.getEntity();
        Active a = projectile(proj);
        if (a == null) return;
        Settings s = a.settings(Settings.class);
        LaunchInfo info = ForceApiEngine.launchInfo(proj);
        if (info != null && info.extra() && !s.includeExtra()) return;

        Location loc;
        if (e.getHitEntity() != null) loc = e.getHitEntity().getLocation();
        else if (e.getHitBlock() != null) loc = e.getHitBlock().getLocation().add(0.5, 1, 0.5);
        else loc = proj.getLocation();
        loc.getWorld().strikeLightningEffect(loc);

        if (e.getHitEntity() instanceof LivingEntity target && s.damage() > 0) {
            Entity shooter = proj.getShooter() instanceof Entity en ? en : null;
            // 투사체 본 피해 처리가 끝난 다음 틱에 추가 피해 (무적시간에 씹히지 않도록)
            PlatformScheduler.runEntity(target, () -> {
                if (!target.isValid()) return;
                target.setNoDamageTicks(0);
                if (shooter != null) target.damage(s.damage(), shooter);
                else target.damage(s.damage());
            });
        }
    }
}
