package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 무기에 새기는 권능 속성: 공간, 파괴, 전쟁, 포식 */
final class RuneMight {
    private static final int SPACE = 0x4ad8ff, RUIN = 0xff3a1c, WAR = 0xffb03a, DEVOUR = 0x1c0c24;

    /** 공간절단이 지나간 자리 */
    private record Seam(Vector from, Vector to) {
        double distance(Vector point) {
            Vector way = to.clone().subtract(from);
            double length = way.lengthSquared(), at = length < 1e-6 ? 0 : Math.clamp(point.clone().subtract(from).dot(way) / length, 0, 1);
            return point.distance(at(at));
        }

        Vector at(double rate) { return from.clone().add(to.clone().subtract(from).multiply(rate)); }
    }

    private record Gate(Location at, long until) {}

    /** 전투가 이어지는 동안 쌓이는 전의 */
    private static final class Morale {
        volatile int stacks;
        long next;
        volatile long avatar;
    }

    /** 능력치를 빼앗긴 적 */
    private record Sap(int stacks, long until) {}

    /** 빼앗아 온 힘. attack 은 늘어난 공격력(%) */
    private record Feast(int stacks, double health, double attack, long until) {}

    private final JavaPlugin plugin;
    private final RuneCombat combat;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneStatus status;
    private final RuneBadges badges;
    private final RuneEpic epic;
    private final Map<UUID, Gate> gates = new ConcurrentHashMap<>();
    /** 때린 사람 → 맞은 적 → 쌓인 피해 */
    private final Map<UUID, Map<UUID, Double>> ruins = new ConcurrentHashMap<>();
    private final Map<UUID, Morale> morales = new ConcurrentHashMap<>();
    private final Map<UUID, Sap> saps = new ConcurrentHashMap<>();
    private final Map<UUID, Feast> feasts = new ConcurrentHashMap<>();

    RuneMight(JavaPlugin plugin, RuneCombat combat, RuneForce force, RuneFx fx, RuneStatus status, RuneBadges badges, RuneEpic epic) {
        this.plugin = plugin;
        this.combat = combat;
        this.force = force;
        this.fx = fx;
        this.status = status;
        this.badges = badges;
        this.epic = epic;
    }

    private void on(LivingEntity target, Runnable action) { Scheduler.runEntity(plugin, target, () -> { if (!target.isDead()) action.run(); }); }

    private static boolean here(Player player, Location at) { return !player.isDead() && player.getWorld() == at.getWorld(); }

    /** @return 때리기 전에 피해에 곱할 값 */
    double boost(Player player, Rune rune, LivingEntity target) {
        long now = System.currentTimeMillis();
        return switch (rune.element().id()) {
            case "destruction" -> {
                AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
                yield max == null ? 1 : 1 + rune.number("end-damage") / 100 * Math.clamp(1 - target.getHealth() / max.getValue(), 0, 1);
            }
            case "war" -> {
                Morale morale = combat.fighting(player) > 0 ? morales.get(player.getUniqueId()) : null;
                yield morale == null ? 1 : (1 + morale.stacks * rune.number("war-damage") / 100) * (morale.avatar > now ? 1 + rune.number("avatar-damage") / 100 : 1);
            }
            case "devour" -> {
                Feast feast = feasts.get(player.getUniqueId());
                yield feast == null || feast.until() < now ? 1 : 1 + (feast.attack() + feast.health() * rune.number("gorge-damage")) / 100;
            }
            default -> 1;
        };
    }

    // ------------------------------------------------------------ 공간
    /** 앞과 양옆으로 참격을 날리고, 잠시 뒤 베인 자리가 터짐 */
    void cut(Player player, Rune rune) {
        Location start = player.getLocation(), eye = player.getEyeLocation();
        double range = rune.number("cut-range"), angle = Math.toRadians(rune.number("cut-angle")), radius = rune.number("cut-radius");
        fx.sound(start, rune, "cut");
        Set<UUID> done = ConcurrentHashMap.newKeySet();
        List<Seam> seams = new ArrayList<>();
        for (double turn : new double[] {0, angle, -angle}) {
            Vector way = eye.getDirection().rotateAroundY(turn);
            double reach = epic.fly(player, way, "cut_space", range, rune.number("cut-speed"), (float) Math.clamp(rune.number("cut-size"), 0.5, 10), SPACE, done, enemy -> force.damage(player, enemy, rune.number("cut-damage"), true, hit -> fx.burst("space", RuneFx.middle(hit), 1.8f)));
            Vector from = eye.toVector().subtract(new Vector(0, 0.4, 0));
            seams.add(new Seam(from.clone().add(way.clone().multiply(1.2)), from.clone().add(way.clone().multiply(Math.max(1.3, reach)))));
        }
        int delay = Math.max(8, rune.ticks("cut-delay"));
        long end = System.currentTimeMillis() + delay * 50L;
        for (Seam seam : seams) for (double rate : new double[] {0.2, 0.6, 1}) fx.linger("seam", seam.at(rate).toLocation(start.getWorld()), 1.6f, () -> System.currentTimeMillis() < end);
        if (rune.has("fold-power")) for (int early : new int[] {8, 4}) Scheduler.runPlayerLater(plugin, player, () -> { // 터지기 직전에 베인 자리로 끌려옴
            if (here(player, start)) for (LivingEntity enemy : along(player, start, range, seams, rune.number("fold-radius"))) on(enemy, () -> {
                Vector at = enemy.getLocation().toVector();
                Seam near = seams.stream().min(java.util.Comparator.comparingDouble(seam -> seam.distance(at))).orElseThrow();
                double rate = Math.clamp(at.clone().subtract(near.from()).dot(near.to().clone().subtract(near.from())) / Math.max(1e-6, near.to().distanceSquared(near.from())), 0, 1);
                Location goal = near.at(rate).toLocation(start.getWorld());
                force.push(enemy, goal, -Math.min(rune.number("fold-power"), at.distance(goal.toVector().setY(at.getY())) * 0.4), 0.1);
            });
        }, delay - early);
        Scheduler.runPlayerLater(plugin, player, () -> {
            for (Seam seam : seams) for (double rate : new double[] {0.1, 0.4, 0.7, 1}) {
                Location at = seam.at(rate).toLocation(start.getWorld());
                fx.burst("space", at, (float) radius * 1.5f);
                fx.dust(at, SPACE, 1.4f, 8, radius * 0.4);
            }
            fx.sound(start, rune, "burst");
            if (here(player, start)) for (LivingEntity enemy : along(player, start, range, seams, radius)) force.damage(player, enemy, rune.number("cut-burst"), true);
        }, delay);
    }

    /** 베인 자리에서 radius 안의 적 */
    private List<LivingEntity> along(Player player, Location start, double range, List<Seam> seams, double radius) {
        return force.enemies(player, start, range + radius + 2).stream().filter(enemy -> {
            Vector middle = RuneFx.middle(enemy).toVector();
            return seams.stream().anyMatch(seam -> seam.distance(middle) <= radius + enemy.getWidth() / 2);
        }).toList();
    }

    /** 처음에는 문을 열고, 문이 열려 있으면 그 자리로 돌아감 */
    void gate(Player player, Rune rune) {
        Gate open = gates.remove(player.getUniqueId());
        Location from = player.getLocation();
        if (open == null || open.until() < System.currentTimeMillis() || open.at().getWorld() != from.getWorld()) {
            if (!combat.take(player, "space-gate", rune.millis("gate-every"))) return;
            long until = System.currentTimeMillis() + rune.millis("gate-time");
            Gate gate = new Gate(from, until);
            gates.put(player.getUniqueId(), gate);
            badges.put(player, "gate", rune.millis("gate-time"), 0);
            fx.linger("gate", from.clone().add(0, 1.1, 0), 2.4f, () -> gates.get(player.getUniqueId()) == gate && System.currentTimeMillis() < until);
            fx.sound(from, rune, "gate");
            return;
        }
        badges.remove(player.getUniqueId(), "gate");
        if (!RuneCombat.roomy(open.at()) || !player.getWorld().getWorldBorder().isInside(open.at())) return; // 문이 막힘
        Location goal = open.at().clone();
        goal.setYaw(from.getYaw());
        goal.setPitch(from.getPitch());
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, goal);
        for (Location at : List.of(from, goal)) {
            fx.burst("space", at.clone().add(0, 1, 0), (float) rune.number("gate-radius") * 1.4f);
            fx.dust(at.clone().add(0, 1, 0), SPACE, 1.5f, 30, 0.7);
            fx.sound(at, rune, "leap");
        }
        Set<UUID> done = ConcurrentHashMap.newKeySet();
        Scheduler.runPlayerLater(plugin, player, () -> { // 두 문이 가까워도 한 번만 맞음
            for (Location at : List.of(from, goal)) if (here(player, at)) for (LivingEntity enemy : force.enemies(player, at, rune.number("gate-radius"))) if (done.add(enemy.getUniqueId())) force.damage(player, enemy, rune.number("gate-damage"), true, hit -> force.push(hit, at, 0.5, 0.2));
        }, 1);
    }

    /** 주변 지형이 솟아 적을 가두었다가 안쪽으로 무너짐 */
    void distort(Player player, Rune rune, LivingEntity target) {
        Location at = target.getLocation();
        double radius = rune.number("distort-radius");
        int time = Math.max(5, rune.ticks("distort-time"));
        fx.terrain(at, radius, time);
        fx.sound(at, rune, "raise");
        List<LivingEntity> caught = force.enemies(player, at, radius);
        for (LivingEntity enemy : caught) on(enemy, () -> {
            status.root(enemy, time);
            status.change(enemy, Attribute.JUMP_STRENGTH, "cage_jump", Operation.MULTIPLY_SCALAR_1, -1, time);
            badges.put(enemy, "root", time * 50L, 0);
        });
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.burst("space", at.clone().add(0, 1.2, 0), (float) radius * 1.8f);
            fx.debris(at.clone().add(0, 0.5, 0), Material.STONE, 60, radius * 0.4);
            fx.sound(at, rune, "crush");
            if (here(player, at)) for (LivingEntity enemy : caught) if (enemy.getWorld() == at.getWorld() && enemy.getLocation().distance(at) <= radius + 2) force.damage(player, enemy, rune.number("distort-damage"), true);
        }, time);
    }

    // ------------------------------------------------------------ 파괴
    /** @param burst 쌓인 피해가 터지는 공격인지 */
    void ruin(Player player, Rune rune, LivingEntity target, double dealt, boolean burst) {
        Map<UUID, Double> own = ruins.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        double stored = own.merge(target.getUniqueId(), dealt * rune.number("shatter-percent") / 100, Double::sum);
        on(target, () -> fx.dust(RuneFx.middle(target), RUIN, 1.1f, 5, 0.3));
        if (!burst) {
            badges.put(target, "shattered", 6000, 0);
            return;
        }
        own.remove(target.getUniqueId());
        badges.remove(target.getUniqueId(), "shattered");
        force.damage(player, target, stored, true);
        on(target, () -> {
            fx.burst("ruin", RuneFx.middle(target), 2.4f);
            fx.debris(RuneFx.middle(target), Material.NETHERRACK, 20, 0.35);
            fx.sound(target.getLocation(), rune, "shatter");
            if (target instanceof Player other && rune.has("shield-break")) {
                other.setCooldown(Material.SHIELD, Math.max(1, rune.ticks("shield-break")));
            }
        });
    }

    void wreck(Player player, Rune rune, LivingEntity target) {
        Location at = target.getLocation();
        double radius = rune.number("wreck-radius");
        blast(at, radius);
        fx.sound(at, rune, "wreck");
        for (LivingEntity enemy : force.enemies(player, at, radius)) {
            on(enemy, () -> { if (enemy.getAbsorptionAmount() > 0) enemy.setAbsorptionAmount(Math.max(0, enemy.getAbsorptionAmount() - rune.number("wreck-strip"))); });
            force.damage(player, enemy, rune.number("wreck-damage"), true, hit -> force.push(hit, at, 0.25, 0.3));
        }
    }

    private void blast(Location at, double radius) {
        fx.burst("ruin", at.clone().add(0, 1, 0), (float) radius * 1.7f);
        fx.ground("crater", at, (float) radius * 2);
        fx.debris(at.clone().add(0, 0.3, 0), Material.NETHERRACK, 50, radius * 0.4);
        fx.particles(at.clone().add(0, 0.8, 0), "lava", 18, radius * 0.25);
        fx.particles(at.clone().add(0, 0.8, 0), "large_smoke", 14, radius * 0.25);
    }

    /** 바라보는 곳으로 천천히 날아가 적이나 벽에 닿으면 터짐 */
    void doom(Player player, Rune rune) {
        if (!combat.take(player, "destruction-doom", rune.millis("doom-every"))) return;
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        double range = rune.number("doom-range");
        RayTraceResult wall = player.getWorld().rayTraceBlocks(eye, way, range, FluidCollisionMode.NEVER, true);
        double reach = wall == null ? range : Math.max(0.5, wall.getHitPosition().distance(eye.toVector()) - 0.4);
        Location at = eye.clone().add(way.clone().multiply(0.5));
        ItemDisplay shown = fx.sprite("doom", at, new Vector3f(2.2f), new Quaternionf(), Display.Billboard.CENTER);
        boolean[] alive = {true};
        long end = System.currentTimeMillis() + 15_000;
        fx.loop(shown, "doom", 2, () -> alive[0] && System.currentTimeMillis() < end);
        fx.sound(eye, rune, "doom");
        roll(player, rune, at, way, 0.5, reach, shown, alive);
    }

    private void roll(Player player, Rune rune, Location at, Vector way, double gone, double reach, ItemDisplay shown, boolean[] alive) {
        if (!here(player, at)) {
            alive[0] = false;
            return;
        }
        fx.dust(at, RUIN, 1.6f, 6, 0.4);
        fx.particles(at, "large_smoke", 2, 0.2);
        boolean touched = force.enemies(player, at, 3).stream().anyMatch(enemy -> enemy.getBoundingBox().expand(0.9).contains(at.toVector()));
        if (touched || gone >= reach) {
            alive[0] = false;
            double radius = rune.number("doom-radius");
            blast(at, radius);
            fx.sound(at, rune, "ruin");
            for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("doom-damage"), true, hit -> force.push(hit, at, 0.5, 0.3));
            return;
        }
        double step = Math.min(Math.max(0.2, rune.number("doom-speed")), reach - gone);
        Location next = at.clone().add(way.clone().multiply(step));
        fx.move(shown, next);
        Scheduler.runPlayerLater(plugin, player, () -> roll(player, rune, next, way, gone + step, reach, shown, alive), 1);
    }

    // ------------------------------------------------------------ 전쟁
    /** 전투 중에 0.5초마다 */
    void rouse(Player player, Rune rune) {
        long now = System.currentTimeMillis();
        Morale morale = morales.computeIfAbsent(player.getUniqueId(), ignored -> {
            Morale fresh = new Morale();
            fresh.next = now + rune.millis("war-every");
            return fresh;
        });
        int most = Math.max(1, rune.whole("war-stacks"));
        if (now >= morale.next) {
            morale.next = Math.max(now - 1000, morale.next) + rune.millis("war-every"); // 0.5초마다 보므로 남은 몫을 다음으로 넘김
            if (morale.stacks < most) {
                morale.stacks++;
                fx.dust(player.getLocation().add(0, 1, 0), WAR, 1.2f, 4 + morale.stacks, 0.4);
            }
        }
        if (morale.stacks > 0) badges.put(player, "war", 1500, morale.stacks);
        if (morale.stacks >= most && rune.has("avatar-time") && combat.take(player, "war-avatar", rune.millis("avatar-every"))) {
            morale.avatar = now + rune.millis("avatar-time");
            badges.put(player, "avatar", rune.millis("avatar-time"), 0);
            fx.rise("banner", player.getLocation(), 4f, 5f);
            fx.ground("quake", player.getLocation(), 5f);
            fx.sound(player.getLocation(), rune, "avatar");
        }
        if (morale.avatar > now) {
            fx.dust(player.getLocation().add(0, 1.2, 0), RUIN, 1.5f, 10, 0.5);
            fx.particles(player.getLocation().add(0, 0.4, 0), "flame", 6, 0.35);
        }
    }

    /** @return 화신이 된 동안 줄어드는 피해(%) */
    double reduce(Player player, Rune held) {
        Morale morale = morales.get(player.getUniqueId());
        return morale == null || morale.avatar < System.currentTimeMillis() || held == null || !held.is("war") ? 0 : held.number("avatar-reduce");
    }

    void cry(Player player, Rune rune) {
        Location at = player.getLocation();
        double radius = rune.number("cry-radius");
        fx.rise("banner", at, 3f, 3.6f);
        fx.ground("gust", at, (float) radius * 2);
        fx.sound(at, rune, "cry");
        for (Entity entity : at.getWorld().getNearbyEntities(at, radius, radius, radius)) if (entity instanceof Player ally && force.allied(player, ally) && ally.getLocation().distanceSquared(at) <= radius * radius) on(ally, () -> {
            force.heal(ally, rune.number("cry-heal"));
            status.change(ally, Attribute.MOVEMENT_SPEED, "war_cry", Operation.ADD_SCALAR, rune.number("cry-speed") / 100, rune.ticks("cry-time"));
            fx.dust(ally.getLocation().add(0, 1, 0), WAR, 1.3f, 14, 0.4);
        });
        for (LivingEntity enemy : force.enemies(player, at, radius)) on(enemy, () -> {
            status.dull(enemy, "war", rune.number("cry-weaken"), rune.ticks("cry-time"));
            badges.put(enemy, "weakened", rune.millis("cry-time"), 0);
        });
    }

    /** 앞으로 돌진하며 부딪친 적을 한 번씩 침 */
    void charge(Player player, Rune rune) {
        if (!combat.take(player, "war-charge", rune.millis("charge-every"))) return;
        Vector way = player.getLocation().getDirection().setY(0);
        if (way.lengthSquared() < 0.01) return;
        way.normalize();
        Morale morale = morales.get(player.getUniqueId());
        double damage = rune.number("charge-damage") + (morale == null || combat.fighting(player) == 0 ? 0 : morale.stacks) * rune.number("charge-bonus");
        player.setVelocity(way.clone().multiply(Math.clamp(rune.number("charge-power"), 0.1, 4)).setY(0.25));
        fx.sound(player.getLocation(), rune, "charge");
        Set<UUID> done = ConcurrentHashMap.newKeySet();
        for (int tick = 0; tick < 12; tick++) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.isDead()) return;
            Location at = player.getLocation();
            fx.dust(at.clone().add(0, 0.8, 0), WAR, 1.4f, 5, 0.35);
            for (LivingEntity enemy : force.enemies(player, at, 2)) if (done.add(enemy.getUniqueId())) force.damage(player, enemy, damage, true, hit -> {
                force.push(hit, hit.getLocation().subtract(way), 0.7, 0.35);
                fx.burst("ruin", RuneFx.middle(hit), 2f);
                fx.sound(hit.getLocation(), rune, "impact");
            });
        }, 1L + tick);
    }

    // ------------------------------------------------------------ 포식
    void feed(Player player, Rune rune) {
        List<LivingEntity> prey = force.enemies(player, player.getLocation(), rune.number("feed-radius")).stream().limit(Math.clamp(rune.whole("feed-targets"), 1, 20)).toList();
        if (prey.isEmpty()) return;
        fx.sound(player.getLocation(), rune, "feed");
        for (LivingEntity target : prey) {
            sap(player, rune, target);
            feeler(player, target, Math.max(14, rune.ticks("drain-time")));
            if (rune.has("drain-damage")) for (int beat = 1; beat <= Math.clamp(rune.whole("drain-time"), 1, 20); beat++) Scheduler.runPlayerLater(plugin, player, () -> {
                if (!here(player, target.getLocation()) || target.isDead()) return;
                force.damage(player, target, rune.number("drain-damage"), true, hit -> {
                    fx.sound(hit.getLocation(), rune, "drain");
                    Scheduler.runEntity(plugin, player, () -> force.heal(player, rune.number("drain-heal")));
                });
            }, beat * 20L);
        }
    }

    /** 적의 최대 체력, 공격력, 방어력을 실제로 깎고 그만큼 내 것으로 만듦 */
    private void sap(Player player, Rune rune, LivingEntity target) {
        on(target, () -> {
            AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
            if (max == null || !force.harmable(player, target)) return;
            long now = System.currentTimeMillis();
            int ticks = Math.max(20, rune.ticks("feed-time"));
            Sap before = saps.get(target.getUniqueId());
            int had = before == null || before.until() < now ? 0 : before.stacks(), stacks = Math.max(had, Math.min(Math.max(1, rune.whole("feed-stacks")), had + 1));
            saps.put(target.getUniqueId(), new Sap(stacks, now + ticks * 50L));
            double taken = Math.max(0, status.amount(target, Attribute.MAX_HEALTH, "devour")), whole = max.getValue() + taken;
            double health = Math.min(stacks * rune.number("feed-health"), whole * (1 - Math.clamp(rune.number("feed-floor"), 5, 100) / 100));
            status.change(target, Attribute.MAX_HEALTH, "devour", Operation.ADD_NUMBER, -health, ticks);
            status.change(target, Attribute.ARMOR, "devour_armor", Operation.ADD_NUMBER, -stacks * rune.number("feed-armor"), ticks);
            status.dull(target, "devour", stacks * rune.number("feed-attack"), ticks);
            badges.put(target, "sapped", ticks * 50L, stacks);
            fx.burst("devour", RuneFx.middle(target), 1.8f);
            fx.dust(RuneFx.middle(target), DEVOUR, 1.5f, 14, 0.35);
            Scheduler.runEntity(plugin, player, () -> {
                if (!player.isDead()) feast(player, rune, ticks);
            });
        });
    }

    private void feast(Player player, Rune rune, int ticks) {
        long now = System.currentTimeMillis();
        Feast before = feasts.get(player.getUniqueId());
        int stacks = Math.min(Math.max(1, rune.whole("feast-stacks")), (before == null || before.until() < now ? 0 : before.stacks()) + 1);
        double health = stacks * rune.number("feed-health");
        feasts.put(player.getUniqueId(), new Feast(stacks, health, stacks * rune.number("feed-attack"), now + ticks * 50L));
        status.change(player, Attribute.MAX_HEALTH, "feast", Operation.ADD_NUMBER, health, ticks);
        status.change(player, Attribute.ARMOR, "feast_armor", Operation.ADD_NUMBER, stacks * rune.number("feed-armor"), ticks);
        force.heal(player, rune.number("feed-health"));
        badges.put(player, "feast", ticks * 50L, stacks);
    }

    /** 적에게 박힌 촉수. 옆에서도 보이도록 그림 두 장을 엇갈려 놓음 */
    private void feeler(Player player, LivingEntity target, int ticks) {
        Location from = RuneFx.middle(target);
        ItemDisplay flat = fx.sprite("feeler", from, new Vector3f(0.1f), new Quaternionf(), Display.Billboard.FIXED), upright = fx.sprite("feeler", from, new Vector3f(0.1f), new Quaternionf(), Display.Billboard.FIXED);
        long end = System.currentTimeMillis() + ticks * 50L;
        boolean[] alive = {true};
        fx.loop(flat, "feeler", 2, () -> alive[0] && System.currentTimeMillis() < end);
        fx.loop(upright, "feeler", 2, () -> alive[0] && System.currentTimeMillis() < end);
        for (int tick = 0; tick < ticks; tick += 2) Scheduler.runPlayerLater(plugin, player, () -> {
            Location to = player.getLocation().add(0, 1.1, 0), prey = RuneFx.middle(target);
            if (!alive[0] || target.isDead() || !target.isValid() || !here(player, prey) || prey.distanceSquared(to) > 400) {
                alive[0] = false;
                return;
            }
            fx.stretch(flat, to, prey, 0.9f, 0);
            fx.stretch(upright, to, prey, 0.9f, Math.PI / 2);
            fx.dust(prey, DEVOUR, 1.2f, 2, 0.2);
        }, 1L + tick);
    }

    void maw(Player player, Rune rune) {
        Location at = player.getLocation();
        double radius = rune.number("maw-radius");
        List<LivingEntity> prey = force.enemies(player, at, radius);
        if (prey.isEmpty() || !combat.take(player, "devour-maw", rune.millis("maw-every"))) return;
        fx.ground("maw", at, (float) radius * 2);
        fx.dust(at.clone().add(0, 0.5, 0), DEVOUR, 2f, 40, radius * 0.4);
        fx.sound(at, rune, "maw");
        for (LivingEntity enemy : prey) {
            force.damage(player, enemy, rune.number("maw-damage"), true, hit -> {
                fx.burst("devour", RuneFx.middle(hit), 3f);
                force.push(hit, at, -rune.number("maw-pull"), 0.2);
            });
            sap(player, rune, enemy);
            feeler(player, enemy, 14);
        }
    }

    // ------------------------------------------------------------ 정리
    /** 전투가 끝난 뒤 새로 싸울 때 */
    void calm(UUID id) {
        morales.remove(id);
        ruins.remove(id);
    }

    void died(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        calm(id);
        saps.remove(id);
        feasts.remove(id);
        ruins.values().forEach(own -> own.remove(id));
    }

    void quit(Player player) {
        died(player);
        gates.remove(player.getUniqueId());
    }

    void prune() {
        long now = System.currentTimeMillis();
        gates.values().removeIf(gate -> gate.until() < now);
        saps.values().removeIf(sap -> sap.until() < now);
        feasts.values().removeIf(feast -> feast.until() < now);
    }
}
