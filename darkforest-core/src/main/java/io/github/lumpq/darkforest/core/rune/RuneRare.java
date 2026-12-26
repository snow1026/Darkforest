package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 피를 뺀 희귀 속성: 빛(활), 어둠(무기), 영혼(갑옷), 중력(무기) */
final class RuneRare {
    static final int LIGHT = 0xffe98a, DARK = 0x4a2a78, SOUL = 0x5ce8e0, GRAVITY = 0x8a5cff;

    /** 모은 영혼 */
    private record Souls(int count, long until) {}

    private final JavaPlugin plugin;
    private final RuneCombat combat;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneStatus status;
    private final RuneBadges badges;
    /** 빛나는 적 → 끝나는 시각 */
    private final Map<UUID, Long> lit = new ConcurrentHashMap<>();
    /** 그림자 걸음 뒤 어디서 때려도 암습이 되는 시각 */
    private final Map<UUID, Long> veiled = new ConcurrentHashMap<>();
    /** 마지막 공격이 암습이었던 사람 */
    private final Set<UUID> ambushed = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Souls> souls = new ConcurrentHashMap<>();

    RuneRare(JavaPlugin plugin, RuneCombat combat, RuneForce force, RuneFx fx, RuneStatus status, RuneBadges badges) {
        this.badges = badges;
        this.plugin = plugin;
        this.combat = combat;
        this.force = force;
        this.fx = fx;
        this.status = status;
    }

    /** @return 때리기 전에 피해에 곱할 값 */
    double boost(Player player, Rune rune, LivingEntity target) {
        long now = System.currentTimeMillis();
        if (rune.is("light")) {
            if (lit.getOrDefault(target.getUniqueId(), 0L) <= now) return 1;
            boolean far = player.getWorld() == target.getWorld() && player.getLocation().distanceSquared(target.getLocation()) >= Math.pow(rune.number("far-range"), 2);
            return 1 + rune.number("lit-damage") * (far && rune.has("far-rate") ? rune.number("far-rate") : 1) / 100;
        }
        if (!rune.is("dark")) return 1;
        boolean ambush = veiled.getOrDefault(player.getUniqueId(), 0L) > now || behind(player, target);
        if (ambush) ambushed.add(player.getUniqueId());
        else ambushed.remove(player.getUniqueId());
        return ambush ? 1 + rune.number("ambush") / 100 : 1;
    }

    private static boolean behind(Player player, LivingEntity target) {
        Vector way = target.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0), facing = target.getLocation().getDirection().setY(0);
        return way.lengthSquared() > 0.01 && facing.lengthSquared() > 0.01 && way.normalize().dot(facing.normalize()) > 0.4;
    }

    private void on(LivingEntity target, Runnable action) { Scheduler.runEntity(plugin, target, () -> { if (!target.isDead()) action.run(); }); }

    // ------------------------------------------------------------ 빛
    void light(Player player, Rune rune, LivingEntity target, boolean blind, boolean pillar) {
        lit.put(target.getUniqueId(), System.currentTimeMillis() + rune.millis("lit-time"));
        badges.put(target, "lit", rune.millis("lit-time"), 0);
        force.damage(player, target, rune.number("damage"), true);
        on(target, () -> {
            target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, Math.max(1, rune.ticks("lit-time")), 0, false, false, false));
            if (blind) target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.max(1, rune.ticks("blind")), 0, false, false, true));
            fx.burst("flash", RuneFx.middle(target), blind ? 2.2f : 1.3f);
            fx.dust(RuneFx.middle(target), LIGHT, 1f, 6, 0.3);
            fx.sound(target.getLocation(), rune, "hit");
        });
        if (!pillar) return;
        // 맞은 자리에 예고가 뜨고 잠시 뒤 기둥이 떨어짐
        on(target, () -> {
            Location ground = target.getLocation();
            float radius = (float) rune.number("pillar-radius");
            fx.ground("halo", ground, radius * 2);
            fx.sound(ground, rune, "warn");
            Scheduler.runPlayerLater(plugin, player, () -> {
                fx.rise("pillar", ground, radius * 1.6f, 8);
                fx.dust(ground.clone().add(0, 1, 0), LIGHT, 1.4f, 40, radius * 0.4);
                fx.sound(ground, rune, "pillar");
                if (player.isDead() || player.getWorld() != ground.getWorld()) return;
                for (LivingEntity enemy : force.enemies(player, ground, radius)) force.damage(player, enemy, rune.number("pillar-damage"), true);
                force.heal(player, rune.number("pillar-heal"));
            }, Math.max(1, rune.ticks("pillar-delay")));
        });
    }

    /** 바라보는 곳으로 모든 적을 꿰뚫는 광선. 벽에서 멈춤 */
    void ray(Player player, Rune rune) {
        if (!combat.take(player, "light-ray", rune.millis("ray-every"))) return;
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        double range = Math.clamp(rune.number("ray-range"), 1, 64), width = Math.max(0.5, rune.number("ray-width"));
        RayTraceResult wall = player.getWorld().rayTraceBlocks(eye, way, range, FluidCollisionMode.NEVER, true);
        double reach = wall == null ? range : wall.getHitPosition().distance(eye.toVector());
        Location end = eye.clone().add(way.clone().multiply(reach));
        fx.beam("beam", eye.clone().add(way.clone().multiply(0.8)).subtract(0, 0.35, 0), end, (float) width * 1.6f);
        fx.burst("flash", end, 2.4f);
        for (double at = 1; at < reach; at += 0.7) fx.dust(eye.clone().add(way.clone().multiply(at)), LIGHT, 1.2f, 1, 0.1);
        fx.sound(eye, rune, "ray");
        for (LivingEntity enemy : force.enemies(player, eye, reach + 2)) {
            Vector to = RuneFx.middle(enemy).toVector().subtract(eye.toVector());
            double along = Math.clamp(to.dot(way), 0, reach);
            if (to.subtract(way.clone().multiply(along)).length() <= width / 2 + enemy.getWidth() / 2 + 0.3) force.damage(player, enemy, rune.number("ray-damage"), true, hit -> fx.burst("flash", RuneFx.middle(hit), 1.8f));
        }
    }

    // ------------------------------------------------------------ 어둠
    void dark(Player player, Rune rune, LivingEntity target, boolean split) {
        boolean ambush = ambushed.remove(player.getUniqueId());
        if (ambush) {
            veiled.remove(player.getUniqueId());
            badges.remove(player.getUniqueId(), "veil");
            on(target, () -> {
                fx.burst("shade", RuneFx.middle(target), 2f);
                fx.dust(RuneFx.middle(target), DARK, 1.3f, 12, 0.35);
                fx.sound(target.getLocation(), rune, "ambush");
                if (rune.has("blind")) target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, Math.max(1, rune.ticks("blind")), 0, false, false, true));
            });
        }
        if (!split) return;
        int clones = Math.clamp(rune.whole("clones"), 1, 12);
        for (int i = 0; i < clones; i++) {
            double angle = Math.PI * 2 * i / clones + 0.6;
            int turn = i;
            Scheduler.runEntityLater(plugin, target, () -> { // 분신이 둘레에서 번갈아 나타나 벰
                if (target.isDead()) return;
                Location middle = RuneFx.middle(target), from = middle.clone().add(Math.cos(angle) * 1.8, 0, Math.sin(angle) * 1.8);
                fx.rise("shade", from.clone().subtract(0, target.getHeight() / 2, 0), 1.4f, 2f);
                from.setDirection(middle.toVector().subtract(from.toVector()));
                fx.slash("slash_dark", from.add(from.getDirection().multiply(0.8)), 2.6f, turn % 2 == 0 ? -30 : 150);
                fx.sound(middle, rune, "clone", turn * 0.1f);
                force.damage(player, target, rune.number("clone-damage"), true);
            }, 3L + i * 4L);
        }
    }

    /** @return 바라보는 적. 없으면 null */
    LivingEntity aimed(Player player, double range) {
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        return force.enemies(player, player.getLocation(), range).stream().filter(player::hasLineOfSight)
                .filter(enemy -> aim(eye, way, enemy) > 0.85).max(Comparator.comparingDouble(enemy -> aim(eye, way, enemy))).orElse(null);
    }

    /** 바라보는 적의 등 뒤로 이동. 설 자리가 없으면 가지 않음 */
    void step(Player player, Rune rune) {
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        LivingEntity target = aimed(player, rune.number("step-range"));
        if (target == null) return;
        Vector facing = target.getLocation().getDirection().setY(0);
        if (facing.lengthSquared() < 0.01) facing = way.clone().setY(0);
        Location to = null;
        for (double turn : new double[] {180, 150, -150, 120, -120}) {
            Location spot = target.getLocation().add(facing.clone().normalize().rotateAroundY(Math.toRadians(turn)).multiply(1.3 + target.getWidth() / 2));
            for (double up = 0; up <= 1.01 && to == null; up += 0.5) if (RuneCombat.roomy(spot.clone().add(0, up, 0))) to = spot.clone().add(0, up, 0);
            if (to != null) break;
        }
        if (to == null || !player.getWorld().getWorldBorder().isInside(to) || !combat.take(player, "dark-step", rune.millis("step-every"))) return;
        to.setDirection(target.getLocation().toVector().subtract(to.toVector()).setY(0));
        Location from = player.getLocation(), goal = to;
        fx.rise("shade", from, 1.8f, 2.4f);
        fx.dust(from.clone().add(0, 1, 0), DARK, 1.5f, 25, 0.4);
        fx.sound(from, rune, "step");
        veiled.put(player.getUniqueId(), System.currentTimeMillis() + rune.millis("step-veil"));
        badges.put(player, "veil", rune.millis("step-veil"), 0);
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, goal);
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.rise("shade", player.getLocation(), 1.8f, 2.4f);
            fx.dust(player.getLocation().add(0, 1, 0), DARK, 1.5f, 25, 0.4);
        }, 2);
    }

    private static double aim(Location eye, Vector way, LivingEntity enemy) { return RuneFx.middle(enemy).toVector().subtract(eye.toVector()).normalize().dot(way); }

    // ------------------------------------------------------------ 영혼
    private int souls(Player player) {
        Souls own = souls.get(player.getUniqueId());
        return own == null || own.until() < System.currentTimeMillis() ? 0 : own.count();
    }

    private void gather(Player player, Rune rune, Location from, int count) {
        if (count <= 0) return;
        fx.chase(player, from, "wisp", SOUL, 0.5, 0.06, () -> {
            souls.put(player.getUniqueId(), new Souls(Math.min(Math.max(1, rune.whole("souls")), souls(player) + count), System.currentTimeMillis() + rune.millis("soul-keep")));
            badges.put(player, "souls", rune.millis("soul-keep"), souls(player));
            fx.sound(player.getLocation(), rune, "gather", souls(player) * 0.04f);
        });
    }

    /** 적에게 맞았을 때 */
    void soul(Player player, Worn worn, LivingEntity target) { if (combat.take(player, "soul-gather", worn.top().millis("soul-every"))) gather(player, worn.top(), RuneFx.middle(target), 1); }

    /** 적을 잡았을 때 */
    void reap(Player player, Worn worn, Location from) {
        if (!worn.has("kill-heal")) return;
        gather(player, worn.top(), from, worn.top().whole("kill-souls"));
        force.heal(player, worn.sum("kill-heal"));
    }

    /** @return 모은 영혼으로 줄어드는 피해(%) */
    double reduce(Player player, Worn worn) { return souls(player) * worn.sum("soul-reduce"); }

    /** 체력이 낮아지면 모은 영혼을 모두 터뜨림 */
    void despair(Player player, Worn worn, double left) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        int count = souls(player);
        if (count == 0 || left <= 0 || !worn.has("burst-damage") || max == null || left > max.getValue() * worn.top().number("burst-below") / 100 || !combat.take(player, "soul-burst", worn.top().millis("burst-every"))) return;
        souls.remove(player.getUniqueId());
        badges.remove(player.getUniqueId(), "souls");
        Rune rune = worn.top();
        double damage = worn.sum("burst-damage") * count, heal = worn.sum("burst-heal") * count;
        Scheduler.runEntity(plugin, player, () -> { // 지금 피해가 들어간 뒤
            if (player.isDead()) return;
            Location at = player.getLocation();
            double radius = rune.number("burst-radius");
            fx.burst("souls", at.clone().add(0, 1, 0), (float) radius * 1.5f);
            fx.ring(at, radius, "soul_fire_flame");
            fx.sound(at, rune, "burst");
            force.heal(player, heal);
            for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, damage, true, hit -> force.push(hit, at, 0.6, 0.25));
        });
    }

    static boolean totem(Player player) { return player.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING || player.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING; }

    /** 죽을 피해를 한 번 막음. 토템을 들고 있으면 토템이 먼저 */
    void revive(Player player, Worn worn, EntityDamageEvent event) {
        if (!worn.has("revive-heal") || event.getFinalDamage() < player.getHealth() || worn.pieces().stream().filter(rune -> rune.has("revive-heal")).count() < worn.top().whole("revive-pieces")) return;
        if (totem(player)) return;
        if (!combat.take(player, "soul-revive", worn.top().millis("revive-every"))) return;
        event.setCancelled(true);
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(Math.clamp(worn.sum("revive-heal"), 1, max == null ? 20 : max.getValue()));
        player.setFireTicks(0);
        player.setNoDamageTicks(Math.max(player.getNoDamageTicks(), worn.top().ticks("revive-safe")));
        fx.burst("souls", player.getLocation().add(0, 1, 0), 5f);
        fx.particles(player.getLocation().add(0, 1, 0), "soul", 40, 0.6);
        fx.sound(player.getLocation(), worn.top(), "revive");
    }

    // ------------------------------------------------------------ 중력
    void gravity(Player player, Rune rune, LivingEntity target, boolean pull) {
        on(target, () -> {
            int ticks = rune.ticks("duration");
            status.change(target, Attribute.MOVEMENT_SPEED, "gravity_speed", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("slow")) / 100, ticks);
            status.change(target, Attribute.JUMP_STRENGTH, "gravity_jump", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("jump-cut")) / 100, ticks);
            badges.put(target, "weight", rune.millis("duration"), 0);
            fx.dust(RuneFx.middle(target), GRAVITY, 1.1f, 8, 0.35);
            if (!pull) return;
            Location at = target.getLocation();
            double radius = rune.number("pull-radius");
            fx.burst("vortex", RuneFx.middle(target), (float) radius);
            fx.sound(at, rune, "pull");
            for (LivingEntity enemy : force.enemies(player, at, radius)) {
                if (enemy != target) on(enemy, () -> force.push(enemy, at, -rune.number("pull-power"), 0.15));
                force.damage(player, enemy, rune.number("pull-damage"), true);
            }
        });
    }

    /** 적이 있는 자리에 생겨 주변을 끌어당기다가 무너지는 중력장 */
    void field(Player player, Rune rune, LivingEntity target) {
        Location at = target.getLocation();
        double radius = rune.number("field-radius");
        int time = Math.max(4, rune.ticks("field-time"));
        long[] end = {System.currentTimeMillis() + time * 50L};
        fx.linger("vortex", at.clone().add(0, 1.4, 0), (float) radius * 0.9f, () -> System.currentTimeMillis() < end[0]);
        fx.sound(at, rune, "field");
        for (int tick = 0; tick < time; tick += 4) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.getWorld() != at.getWorld()) return;
            fx.ring(at, radius, "portal");
            for (LivingEntity enemy : force.enemies(player, at, radius)) on(enemy, () -> force.push(enemy, at, -rune.number("field-power"), 0));
        }, 1L + tick);
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.ground("crush", at, (float) radius * 2);
            fx.sound(at, rune, "collapse");
            if (player.isDead() || player.getWorld() != at.getWorld()) return;
            for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("field-damage"), true);
        }, time + 1L);
    }

    /** 주변의 적을 띄웠다가 내리꽂음 */
    void slam(Player player, Rune rune) {
        Location center = player.getLocation();
        List<LivingEntity> enemies = force.enemies(player, center, rune.number("slam-radius"));
        if (enemies.isEmpty() || !combat.take(player, "gravity-slam", rune.millis("slam-every"))) return;
        int time = Math.max(5, rune.ticks("slam-time"));
        fx.ground("vortex", center, (float) rune.number("slam-radius") * 2);
        fx.sound(center, rune, "lift");
        for (LivingEntity enemy : enemies) on(enemy, () -> {
            enemy.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, time, Math.clamp(rune.whole("slam-lift"), 1, 10) - 1, false, false, true));
            fx.dust(RuneFx.middle(enemy), GRAVITY, 1.4f, 15, 0.4);
            Scheduler.runEntityLater(plugin, enemy, () -> {
                enemy.removePotionEffect(PotionEffectType.LEVITATION);
                enemy.setVelocity(new Vector(0, -1.8, 0));
                enemy.setFallDistance(0);
            }, time);
            Scheduler.runEntityLater(plugin, enemy, () -> {
                if (enemy.isDead()) return;
                enemy.setFallDistance(0); // 떨어진 피해가 따로 들어가지 않게 함
                fx.ground("crush", enemy.getLocation(), 3f);
                fx.sound(enemy.getLocation(), rune, "slam");
                force.damage(player, enemy, rune.number("slam-damage"), true);
            }, time + 4L);
        });
    }

    // ------------------------------------------------------------ 정리
    void quit(Player player) {
        UUID id = player.getUniqueId();
        veiled.remove(id);
        ambushed.remove(id);
        souls.remove(id);
        lit.remove(id);
    }

    /** 죽으면 모은 영혼도 사라짐 */
    void died(LivingEntity entity) {
        souls.remove(entity.getUniqueId());
        lit.remove(entity.getUniqueId());
    }

    void prune() {
        long now = System.currentTimeMillis();
        lit.values().removeIf(until -> until < now);
        veiled.values().removeIf(until -> until < now);
        souls.values().removeIf(own -> own.until() < now);
    }
}
