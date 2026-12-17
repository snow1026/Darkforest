package io.github.lumpq.darkforest.game.ender;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import io.github.lumpq.darkforest.game.nether.Durations;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.EnderDragon;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.util.Vector;

import java.time.Duration;

/** 드래곤 브레스 n발 / 공격력 / 처치 후 폐쇄 / 부활 시 재개방 */
public final class DragonListener implements Listener {

    private final Darkforest plugin;
    private final EndAccess access;
    private boolean spawningExtra = false; // 추가 발사체가 다시 이벤트를 일으키는 재귀 방지

    public DragonListener(Darkforest plugin, EndAccess access) {
        this.plugin = plugin;
        this.access = access;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreath(EntitySpawnEvent e) {
        if (spawningExtra) return;
        if (!(e.getEntity() instanceof DragonFireball base) || !(base.getShooter() instanceof EnderDragon)) return;

        var cfg = plugin.getConfig();
        int count = cfg.getInt("dragon.breath.count", 1);
        if (count <= 1) return;
        double spread = Math.toRadians(cfg.getDouble("dragon.breath.spread-degrees", 12.0));

        Vector dir = base.getAcceleration();
        if (dir.lengthSquared() < 1e-6) dir = base.getVelocity().clone();
        if (dir.lengthSquared() < 1e-6) return;
        final Vector baseDir = dir.clone();
        final Vector baseVel = base.getVelocity().clone();

        spawningExtra = true;
        try {
            for (int i = 1; i < count; i++) {
                double angle = spread * ((double) (i + 1) / 2) * (i % 2 == 1 ? 1 : -1);
                Vector d = baseDir.clone().rotateAroundY(angle);
                Vector v = baseVel.clone().rotateAroundY(angle);
                base.getWorld().spawn(base.getLocation(), DragonFireball.class, f -> {
                    f.setShooter(base.getShooter());
                    f.setDirection(d);
                    f.setVelocity(v);
                });
            }
        } finally {
            spawningExtra = false;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDragonHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof EnderDragon)) return;
        double dmg = plugin.getConfig().getDouble("dragon.attack-damage", -1);
        if (dmg >= 0) e.setDamage(dmg);
    }

    @EventHandler
    public void onDragonDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof EnderDragon dragon)) return;
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("end-close.enabled", false)) return;

        Duration delay = Durations.parse(cfg.getString("end-close.delay", "10m"), Duration.ofMinutes(10));
        access.scheduleDragonClose(delay);
        var time = Placeholder.unparsed("time", Durations.format(delay));
        World world = dragon.getWorld();
        PlatformScheduler.runGlobal(plugin, () -> Bukkit.getOnlinePlayers().forEach(player ->
                PlatformScheduler.runEntity(player, () -> {
                    if (player.getWorld() == world) plugin.send(player, "dragon-killed-closing", time);
                })));
    }

    @EventHandler(ignoreCancelled = true)
    public void onDragonSpawn(EntitySpawnEvent e) {
        if (!(e.getEntity() instanceof EnderDragon)) return;
        if (plugin.getConfig().getBoolean("end-close.reopen-on-respawn", true)) access.clearDragonClosed();
    }
}
