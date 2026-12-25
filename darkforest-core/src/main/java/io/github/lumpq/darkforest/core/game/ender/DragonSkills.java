package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.*;

/** 드래곤 체력 적용 + 스킬(낙뢰/졸개/울부짖음/유성). 1초마다 tick() 호출 */
public final class DragonSkills {

    private final JavaPlugin plugin;
    private final NamespacedKey appliedHealth;
    private final NamespacedKey minionKey;
    private final Map<String, Long> nextRun = new java.util.concurrent.ConcurrentHashMap<>();
    private long seconds = 0;

    public DragonSkills(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
        this.appliedHealth = new NamespacedKey(plugin, "applied_health");
        this.minionKey = new NamespacedKey(plugin, "dragon_minion");
    }

    public void tick() {
        seconds++;
        List<Player> onlinePlayers = new ArrayList<>(Bukkit.getOnlinePlayers());
        Collections.shuffle(onlinePlayers);
        Map<String, ConfigurationSection> ready = new HashMap<>();
        for (String skill : List.of("lightning", "minions", "roar", "meteor")) {
            ConfigurationSection section = ready(skill);
            if (section != null) ready.put(skill, section);
        }
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() != World.Environment.THE_END) continue;
            Scheduler.runGlobal(plugin, () -> tickWorld(w, onlinePlayers, ready));
        }
    }

    private void tickWorld(World w, List<Player> onlinePlayers, Map<String, ConfigurationSection> ready) {
        var battle = w.getEnderDragonBattle();
        if (battle == null) return;
        EnderDragon dragon = battle.getEnderDragon();
        if (dragon == null) return;
        Scheduler.runEntity(plugin, dragon, () -> {
            if (dragon.isDead()) return;
            applyHealth(dragon);
            Location dragonLocation = dragon.getLocation().clone();
            lightning(w, onlinePlayers, ready.get("lightning"));
            minions(w, onlinePlayers, ready.get("minions"));
            roar(w, dragonLocation, onlinePlayers, ready.get("roar"));
            meteor(w, onlinePlayers, ready.get("meteor"));
        });
    }

    private void applyHealth(EnderDragon dragon) {
        double hp = plugin.getConfig().getDouble("dragon.health", -1);
        var pdc = dragon.getPersistentDataContainer();
        Double prev = pdc.get(appliedHealth, PersistentDataType.DOUBLE);
        if (prev != null && prev == hp) return;
        if (hp > 0) {
            var attr = dragon.getAttribute(Attribute.MAX_HEALTH);
            if (attr != null) {
                attr.setBaseValue(hp);
                dragon.setHealth(hp);
            }
        }
        pdc.set(appliedHealth, PersistentDataType.DOUBLE, hp);
    }

    /** 쿨타임이 지났고 enabled 이면 해당 스킬 섹션 반환, 아니면 null */
    private synchronized ConfigurationSection ready(String skill) {
        var s = plugin.getConfig().getConfigurationSection("dragon.skills." + skill);
        if (s == null || !s.getBoolean("enabled", false)) return null;
        long interval = Math.max(1L, (long) s.getDouble("interval-seconds", 30));
        long due = nextRun.computeIfAbsent(skill, ignored -> seconds + interval);
        if (seconds < due) return null;
        nextRun.put(skill, seconds + interval);
        return s;
    }

    private void lightning(World w, List<Player> players, ConfigurationSection s) {
        if (s == null) return;
        int targets = Math.max(0, s.getInt("targets", 1));
        java.util.concurrent.atomic.AtomicInteger remaining = new java.util.concurrent.atomic.AtomicInteger(targets);
        for (Player player : players) Scheduler.runEntity(plugin, player, () -> {
            if (player.getWorld() != w || player.isDead()
                    || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)
                    || remaining.getAndDecrement() <= 0) return;
            player.getWorld().strikeLightning(player.getLocation());
        });
    }

    private void minions(World w, List<Player> players, ConfigurationSection s) {
        if (s == null) return;
        EntityType type;
        try {
            type = EntityType.valueOf(s.getString("entity", "ENDERMITE").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            type = EntityType.ENDERMITE;
        }
        if (!type.isSpawnable() || type.getEntityClass() == null
                || !LivingEntity.class.isAssignableFrom(type.getEntityClass())) {
            type = EntityType.ENDERMITE;
        }
        final EntityType spawnType = type;
        long alive = w.getLivingEntities().stream()
                .filter(entity -> entity.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE)).count();
        long count = Math.min(s.getInt("count", 3), s.getInt("max-alive", 12) - alive);
        if (count <= 0) return;
        java.util.concurrent.atomic.AtomicInteger remaining = new java.util.concurrent.atomic.AtomicInteger(1);
        for (Player target : players) Scheduler.runEntity(plugin, target, () -> {
            if (target.getWorld() != w || target.isDead()
                    || (target.getGameMode() != GameMode.SURVIVAL && target.getGameMode() != GameMode.ADVENTURE)
                    || remaining.getAndDecrement() <= 0) return;
            for (int i = 0; i < count; i++) {
                Location loc = target.getLocation().add(Math.random() * 8 - 4, 0, Math.random() * 8 - 4);
                Entity entity = target.getWorld().spawnEntity(loc, spawnType);
                entity.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);
                if (entity instanceof Mob mob) mob.setTarget(target);
            }
        });
    }

    private void roar(World w, Location dragonLocation, List<Player> players, ConfigurationSection s) {
        if (s == null) return;
        double r = s.getDouble("radius", 20);
        double kb = s.getDouble("knockback", 1.5);
        int blind = s.getInt("blindness-seconds", 3);
        World world = dragonLocation.getWorld();
        if (world != null) Scheduler.runGlobal(plugin,
                () -> {
                    world.playSound(dragonLocation,
                            DarkforestImpl.get().bridge().registries().soundKey(Sound.ENTITY_ENDER_DRAGON_GROWL).toString(),
                            4f, 0.8f);
                    world.spawnParticle(Particle.DRAGON_BREATH, dragonLocation, 80, 2.5, 1.5, 2.5, 0.08);
                    world.spawnParticle(Particle.PORTAL, dragonLocation, 50, 3.0, 1.0, 3.0, 0.15);
                });
        for (Player p : players) {
            Scheduler.runEntity(plugin, p, () -> {
                if (p.getWorld() != w || p.isDead() || p.getLocation().distanceSquared(dragonLocation) > r * r) return;
                Vector dir = p.getLocation().toVector().subtract(dragonLocation.toVector());
                dir.setY(0);
                if (dir.lengthSquared() < 1e-4) dir = new Vector(1, 0, 0);
                p.setVelocity(dir.normalize().multiply(kb).setY(0.5));
                if (blind > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blind * 20, 0));
            });
        }
    }

    private void meteor(World w, List<Player> players, ConfigurationSection s) {
        if (s == null) return;
        int targets = Math.max(0, s.getInt("targets", 2));
        int perTarget = s.getInt("fireballs-per-target", 3);
        double height = s.getDouble("spawn-height", 20);
        float power = (float) s.getDouble("power", 1.0);
        java.util.concurrent.atomic.AtomicInteger remaining = new java.util.concurrent.atomic.AtomicInteger(targets);
        for (Player player : players) Scheduler.runEntity(plugin, player, () -> {
            if (player.getWorld() != w || player.isDead()
                    || (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE)
                    || remaining.getAndDecrement() <= 0) return;
            Location base = player.getLocation();
            for (int j = 0; j < perTarget; j++) {
                var from = base.clone().add(Math.random() * 8 - 4, height, Math.random() * 8 - 4);
                from.setY(Math.min(from.getY(), w.getMaxHeight() - 2));
                w.spawn(from, LargeFireball.class, f -> {
                    f.setShooter(player);
                    f.setYield(power);
                    f.setIsIncendiary(false);
                    f.setDirection(new Vector(0, -1, 0));
                });
            }
        });
    }
}
