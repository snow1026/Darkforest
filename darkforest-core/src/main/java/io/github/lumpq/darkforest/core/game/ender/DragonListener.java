package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.cost.CustomItems;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.cost.CostItems;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.EnderDragon;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/** 드래곤 브레스/공격력/처치 보상/구조물 전리품/엔드 폐쇄 */
public final class DragonListener implements Listener {

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EndAccess access;
    private boolean spawningExtra = false; // 추가 발사체가 다시 이벤트를 일으키는 재귀 방지

    public DragonListener(DarkforestImpl darkforest, EndAccess access) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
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
        dropDragonRewards(dragon);
        if (!cfg.getBoolean("end-close.enabled", true)) return;

        Duration delay = Durations.parse(cfg.getString("end-close.delay", "1m"), Duration.ofMinutes(1));
        access.scheduleDragonClose(delay);
        var time = Placeholder.unparsed("time", Durations.format(delay));
        World world = dragon.getWorld();
        Scheduler.runGlobal(plugin, () -> Bukkit.getOnlinePlayers().forEach(player ->
                Scheduler.runEntity(plugin, player, () -> {
                    if (player.getWorld() == world) darkforest.send(player, "dragon-killed-closing", time);
                })));
    }

    @EventHandler(ignoreCancelled = true)
    public void onDragonSpawn(EntitySpawnEvent e) {
        if (!(e.getEntity() instanceof EnderDragon)) return;
        if (plugin.getConfig().getBoolean("end-close.reopen-on-respawn", true)) access.clearDragonClosed();
    }

    @EventHandler(ignoreCancelled = true)
    public void onStructureLoot(LootGenerateEvent e) {
        var cfg = plugin.getConfig().getConfigurationSection("structure-loot");
        if (cfg == null || !cfg.getBoolean("enabled", true) || e.isPlugin()) return;
        if (e.getLootTable() == null || !e.getLootTable().getKey().getKey().startsWith("chests/")) return;

        CustomItems items = darkforest.enhanceEngine().costs().items();
        addStructureLoot(e, cfg, items, "enchant-dust", 12);
        addStructureLoot(e, cfg, items, "enhance-stone", 10);
    }

    private void addStructureLoot(LootGenerateEvent event, org.bukkit.configuration.ConfigurationSection cfg,
                                  CustomItems items, String id, int defaultMax) {
        var section = cfg.getConfigurationSection(id);
        if (section == null || !section.getBoolean("enabled", true)) return;
        CostItems.Def definition = items.get(id);
        if (definition == null) return;

        double chance = Math.clamp(section.getDouble("chance", 0.2), 0.0, 1.0);
        int stackLimit = Math.max(1, definition.material().getMaxStackSize());
        int min = Math.clamp(section.getInt("min-amount", 1), 1, stackLimit);
        int max = Math.clamp(section.getInt("max-amount", defaultMax), min, stackLimit);
        int maxStacks = Math.clamp(section.getInt("max-stacks", 2), 0, 2);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < maxStacks; i++) {
            if (random.nextDouble() < chance) {
                event.getLoot().add(items.create(definition, random.nextInt(min, max + 1)));
            }
        }
    }

    private void dropDragonRewards(EnderDragon dragon) {
        CustomItems items = darkforest.enhanceEngine().costs().items();
        CostItems.Def dust = items.get("enchant-dust");
        CostItems.Def stone = items.get("enhance-stone");
        if (dust == null && stone == null) {
            plugin.getLogger().warning("드래곤 처치 보상 아이템을 찾을 수 없습니다. costs.yml의 enchant-dust/enhance-stone 정의를 확인하세요.");
            return;
        }

        Location death = dragon.getLocation().clone();
        World world = dragon.getWorld();
        var battle = world.getEnderDragonBattle();
        Location portal = battle == null ? null : battle.getEndPortalLocation();
        double startAngle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        int index = 0;
        if (dust != null) {
            for (int i = 0; i < 6; i++) index = dropReward(world, death, portal, dust, startAngle, index);
        }
        if (stone != null) {
            for (int i = 0; i < 8; i++) index = dropReward(world, death, portal, stone, startAngle, index);
        }
    }

    private int dropReward(World world, Location death, Location portal, CostItems.Def definition,
                           double startAngle, int index) {
        double angle = startAngle + index * (Math.PI * (3 - Math.sqrt(5)));
        double radius = 4.5 + (index % 4) * 0.7;
        Location drop = death.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
        if (portal != null && Math.hypot(drop.getX() - portal.getX(), drop.getZ() - portal.getZ()) < 4.5) {
            double push = Math.atan2(drop.getZ() - portal.getZ(), drop.getX() - portal.getX());
            drop.setX(portal.getX() + Math.cos(push) * 4.5);
            drop.setZ(portal.getZ() + Math.sin(push) * 4.5);
        }
        world.dropItemNaturally(drop, darkforest.enhanceEngine().costs().items().create(definition, 1));
        return index + 1;
    }
}
