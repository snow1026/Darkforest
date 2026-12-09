package io.github.lumpq.darkforest.game.ender;

import io.github.lumpq.darkforest.Darkforest;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** 드래곤 체력 적용 + 스킬(낙뢰/졸개/울부짖음/유성). 1초마다 tick() 호출 */
public final class DragonSkills {

    private final Darkforest plugin;
    private final NamespacedKey appliedHealth;
    private final Map<String, Long> nextRun = new HashMap<>();
    private final Random rnd = new Random();
    private long seconds = 0;

    public DragonSkills(Darkforest plugin) {
        this.plugin = plugin;
        this.appliedHealth = new NamespacedKey(plugin, "applied_health");
    }

    public void tick() {
        seconds++;
        for (World w : Bukkit.getWorlds()) {
            if (w.getEnvironment() != World.Environment.THE_END) continue;
            var battle = w.getEnderDragonBattle();
            if (battle == null) continue;
            EnderDragon dragon = battle.getEnderDragon();
            if (dragon == null || dragon.isDead()) continue;

            applyHealth(dragon);

            List<Player> players = new ArrayList<>();
            for (Player p : w.getPlayers()) {
                if (!p.isDead() && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)) {
                    players.add(p);
                }
            }
            if (players.isEmpty()) continue;

            lightning(w, players);
            minions(w, players);
            roar(w, dragon, players);
            meteor(w, dragon, players);
        }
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
    private ConfigurationSection ready(String skill) {
        var s = plugin.getConfig().getConfigurationSection("dragon.skills." + skill);
        if (s == null || !s.getBoolean("enabled", false)) return null;
        long interval = Math.max(1L, (long) s.getDouble("interval-seconds", 30));
        long due = nextRun.computeIfAbsent(skill, _ -> seconds + interval);
        if (seconds < due) return null;
        nextRun.put(skill, seconds + interval);
        return s;
    }

    private void lightning(World w, List<Player> players) {
        var s = ready("lightning");
        if (s == null) return;
        Collections.shuffle(players, rnd);
        int n = Math.min(s.getInt("targets", 1), players.size());
        for (int i = 0; i < n; i++) w.strikeLightning(players.get(i).getLocation());
    }

    private void minions(World w, List<Player> players) {
        var s = ready("minions");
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
        long alive = w.getEntities().stream().filter(en -> en.getType() == spawnType).count();
        int count = s.getInt("count", 3);
        int max = s.getInt("max-alive", 12);
        Player target = players.get(rnd.nextInt(players.size()));
        for (int i = 0; i < count && alive + i < max; i++) {
            var loc = target.getLocation().add(rnd.nextDouble(-4, 4), 0, rnd.nextDouble(-4, 4));
            var ent = w.spawnEntity(loc, spawnType);
            if (ent instanceof Mob mob) mob.setTarget(target);
        }
    }

    private void roar(World w, EnderDragon dragon, List<Player> players) {
        var s = ready("roar");
        if (s == null) return;
        double r = s.getDouble("radius", 20);
        double kb = s.getDouble("knockback", 1.5);
        int blind = s.getInt("blindness-seconds", 3);
        w.playSound(dragon.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 4f, 0.8f);
        for (Player p : players) {
            if (p.getLocation().distanceSquared(dragon.getLocation()) > r * r) continue;
            Vector dir = p.getLocation().toVector().subtract(dragon.getLocation().toVector());
            dir.setY(0);
            if (dir.lengthSquared() < 1e-4) dir = new Vector(1, 0, 0);
            p.setVelocity(dir.normalize().multiply(kb).setY(0.5));
            if (blind > 0) p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, blind * 20, 0));
        }
    }

    private void meteor(World w, EnderDragon dragon, List<Player> players) {
        var s = ready("meteor");
        if (s == null) return;
        int targets = Math.min(s.getInt("targets", 2), players.size());
        int perTarget = s.getInt("fireballs-per-target", 3);
        double height = s.getDouble("spawn-height", 20);
        float power = (float) s.getDouble("power", 1.0);
        Collections.shuffle(players, rnd);
        for (int i = 0; i < targets; i++) {
            var base = players.get(i).getLocation();
            for (int j = 0; j < perTarget; j++) {
                var from = base.clone().add(rnd.nextDouble(-4, 4), height, rnd.nextDouble(-4, 4));
                from.setY(Math.min(from.getY(), w.getMaxHeight() - 2));
                w.spawn(from, LargeFireball.class, f -> {
                    f.setShooter(dragon);
                    f.setYield(power);
                    f.setIsIncendiary(false);
                    f.setDirection(new Vector(0, -1, 0));
                });
            }
        }
    }
}
