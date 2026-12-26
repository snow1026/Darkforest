package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Boss;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/** 활에 새기는 권능 속성: 시간, 혼돈, 운명 */
final class RuneReality {
    private static final int TIME = 0xffdf8a, CHAOS = 0xd040ff, FATE = 0x7affc8;

    /** 조금 전의 자리와 체력 */
    private record Past(Location at, double health, long time) {}
    private record Charm(UUID master, long until) {}
    private record Misfortune(double percent, long until) {}

    private final JavaPlugin plugin;
    private final RuneCombat combat;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneStatus status;
    private final RuneBadges badges;
    private final RuneRare rare;
    private final Map<UUID, Deque<Past>> pasts = new ConcurrentHashMap<>();
    private final Map<UUID, Charm> charms = new ConcurrentHashMap<>();
    private final Map<UUID, Misfortune> misfortunes = new ConcurrentHashMap<>();

    RuneReality(JavaPlugin plugin, RuneCombat combat, RuneForce force, RuneFx fx, RuneStatus status, RuneBadges badges, RuneRare rare) {
        this.plugin = plugin;
        this.combat = combat;
        this.force = force;
        this.fx = fx;
        this.status = status;
        this.badges = badges;
        this.rare = rare;
    }

    private void on(LivingEntity target, Runnable action) { Scheduler.runEntity(plugin, target, () -> { if (!target.isDead()) action.run(); }); }

    private static boolean here(Player player, Location at) { return !player.isDead() && player.getWorld() == at.getWorld(); }

    private static double roll() { return ThreadLocalRandom.current().nextDouble(100); }

    // ------------------------------------------------------------ 시간
    void time(Player player, Rune rune, LivingEntity target, double dealt, boolean stop) {
        on(target, () -> {
            fx.burst("clock", RuneFx.middle(target), 1.4f);
            fx.dust(RuneFx.middle(target), TIME, 1f, 6, 0.3);
            if (!stop) return;
            int ticks = Math.max(1, rune.ticks("stop-time"));
            long end = System.currentTimeMillis() + ticks * 50L;
            status.hold(target, ticks);
            status.change(target, Attribute.KNOCKBACK_RESISTANCE, "stasis", Operation.ADD_NUMBER, 1, ticks);
            target.setVelocity(new Vector());
            badges.put(target, "stasis", ticks * 50L, 0);
            fx.linger("clock", RuneFx.middle(target), (float) Math.max(2, target.getHeight() * 1.4), () -> System.currentTimeMillis() < end);
            fx.sound(target.getLocation(), rune, "stop");
        });
        Scheduler.runEntityLater(plugin, target, () -> { // 조금 전의 상처가 되풀이됨
            if (target.isDead()) return;
            fx.burst("clock", RuneFx.middle(target), 1.8f);
            fx.sound(target.getLocation(), rune, "echo");
            force.damage(player, target, dealt * rune.number("echo-percent") / 100, true);
        }, Math.max(1, rune.ticks("echo-delay")));
    }

    /** 전투 중에 0.5초마다 지금의 자리와 체력을 기억함 */
    void remember(Player player, Rune rune) {
        if (!rune.has("rewind-heal")) return;
        long now = System.currentTimeMillis();
        Deque<Past> own = pasts.computeIfAbsent(player.getUniqueId(), ignored -> new ArrayDeque<>());
        own.addLast(new Past(player.getLocation(), player.getHealth(), now));
        while (own.getFirst().time() < now - rune.millis("rewind-back") - 300) own.removeFirst();
    }

    void rewind(Player player, Rune rune) {
        Deque<Past> own = pasts.get(player.getUniqueId());
        if (combat.fighting(player) == 0 || own == null || own.isEmpty()) return;
        Past past = own.getFirst();
        Location from = player.getLocation();
        if (past.time() > System.currentTimeMillis() - 1000 || past.at().getWorld() != from.getWorld() || !RuneCombat.roomy(past.at()) || !player.getWorld().getWorldBorder().isInside(past.at()) || !combat.take(player, "time-rewind", rune.millis("rewind-every"))) return;
        own.clear();
        fx.burst("clock", from.clone().add(0, 1, 0), 2.6f);
        fx.dust(from.clone().add(0, 1, 0), TIME, 1.4f, 25, 0.4);
        fx.sound(from, rune, "rewind");
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, past.at());
        double back = Math.min(rune.number("rewind-heal"), past.health() - player.getHealth());
        if (back > 0) force.heal(player, back);
        Scheduler.runPlayerLater(plugin, player, () -> fx.burst("clock", player.getLocation().add(0, 1, 0), 2.6f), 2);
    }

    void zone(Player player, Rune rune, LivingEntity target) {
        Location at = target.getLocation();
        double radius = rune.number("zone-radius");
        int time = Math.max(10, rune.ticks("zone-time"));
        long end = System.currentTimeMillis() + time * 50L;
        fx.carpet("dial", at, (float) radius * 2, () -> System.currentTimeMillis() < end);
        fx.sound(at, rune, "zone");
        for (int tick = 0; tick < time; tick += 5) Scheduler.runPlayerLater(plugin, player, () -> {
            if (here(player, at)) for (LivingEntity enemy : force.enemies(player, at, radius)) on(enemy, () -> {
                status.change(enemy, Attribute.MOVEMENT_SPEED, "time_speed", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("zone-slow")) / 100, 10);
                status.change(enemy, Attribute.ATTACK_SPEED, "time_attack", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("zone-attack")) / 100, 10);
                badges.put(enemy, "stasis", 500, 0);
            });
        }, 1L + tick);
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.burst("clock", at.clone().add(0, 1.2, 0), (float) radius * 1.4f);
            fx.sound(at, rune, "flow");
            if (here(player, at)) for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("zone-damage"), true);
        }, time);
    }

    // ------------------------------------------------------------ 혼돈
    void chaos(Player player, Rune rune, LivingEntity target, boolean charm) {
        warp(player, rune, target, rune.number("warp-damage"));
        if (charm) charm(player, rune, target);
    }

    /** 고정 피해를 주고 네 가지 뒤틀림 가운데 하나를 걺 */
    private void warp(Player player, Rune rune, LivingEntity target, double damage) {
        force.damage(player, target, damage, true);
        int kind = ThreadLocalRandom.current().nextInt(4);
        on(target, () -> {
            int ticks = rune.ticks("warp-time");
            fx.burst("chaos", RuneFx.middle(target), 1.7f);
            fx.dust(RuneFx.middle(target), CHAOS, 1.2f, 8, 0.35);
            fx.sound(target.getLocation(), rune, "warp");
            badges.put(target, "warped", rune.millis("warp-time"), 0);
            switch (kind) {
                case 0 -> status.change(target, Attribute.MOVEMENT_SPEED, "chaos_speed", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("warp-slow")) / 100, ticks);
                case 1 -> status.dull(target, "chaos", rune.number("warp-weaken"), ticks);
                case 2 -> turn(target, (ThreadLocalRandom.current().nextBoolean() ? 1 : -1) * (float) rune.number("warp-turn"));
                default -> {
                    double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    force.push(target, target.getLocation().add(Math.cos(angle), 0, Math.sin(angle)), rune.number("warp-push"), 0.3);
                }
            }
        });
    }

    /** 보는 방향을 돌림. 탈것에 탄 채로 순간이동하면 내려지므로 그때는 하지 않음 */
    private void turn(LivingEntity target, float angle) {
        if (target.isInsideVehicle() || !target.getPassengers().isEmpty()) return;
        Vector going = target.getVelocity();
        Location at = target.getLocation();
        at.setYaw(at.getYaw() + angle);
        Scheduler.teleport(plugin, target, at);
        target.setVelocity(going);
    }

    private void charm(Player player, Rune rune, LivingEntity target) {
        if (target instanceof Boss) return;
        boolean mob = target instanceof Mob;
        long time = rune.millis(mob ? "charm-mob" : "charm-time"), until = System.currentTimeMillis() + time;
        charms.put(target.getUniqueId(), new Charm(player.getUniqueId(), until));
        badges.put(target, "charmed", time, 0);
        Location middle = RuneFx.middle(target);
        fx.burst("charm", middle, 2.6f);
        fx.sound(middle, rune, "charm");
        int gap = mob ? 10 : 2;
        for (int tick = 0; tick < time / 50; tick += gap) Scheduler.runEntityLater(plugin, target, () -> {
            Charm own = charms.get(target.getUniqueId());
            if (target.isDead() || own == null || own.until() != until) return;
            if (target instanceof Mob beast) {
                LivingEntity foe = force.enemies(player, beast.getLocation(), 12).stream().filter(other -> other != beast && other instanceof Mob).findFirst().orElse(null);
                if (beast.getTarget() != foe) beast.setTarget(foe);
            } else if (player.getWorld() == target.getWorld() && player.getLocation().distanceSquared(target.getLocation()) > 4) force.push(target, player.getLocation(), -rune.number("charm-pull"), 0);
            if (ThreadLocalRandom.current().nextInt(mob ? 1 : 4) == 0) fx.particles(target.getLocation().add(0, target.getHeight() + 0.3, 0), "heart", 1, 0.25);
        }, 1L + tick);
    }

    /** 매혹된 적은 자신을 매혹한 사람을 해치지 못함 */
    boolean charmed(LivingEntity attacker, org.bukkit.entity.Entity victim) {
        Charm charm = charms.get(attacker.getUniqueId());
        return charm != null && charm.until() > System.currentTimeMillis() && charm.master().equals(victim.getUniqueId());
    }

    void swap(Player player, Rune rune) {
        LivingEntity target = rare.aimed(player, rune.number("swap-range"));
        if (target == null || target instanceof Boss || target.isInsideVehicle() || !target.getPassengers().isEmpty()) return;
        Location mine = player.getLocation(), theirs = target.getLocation();
        if (!RuneCombat.roomy(theirs) || !combat.take(player, "chaos-swap", rune.millis("swap-every"))) return;
        Location here = theirs.clone(), there = mine.clone();
        here.setDirection(mine.toVector().subtract(theirs.toVector()).setY(0));
        there.setDirection(theirs.toVector().subtract(mine.toVector()).setY(0));
        for (Location at : List.of(mine, theirs)) {
            fx.burst("chaos", at.clone().add(0, 1, 0), 3f);
            fx.dust(at.clone().add(0, 1, 0), CHAOS, 1.5f, 25, 0.4);
            fx.sound(at, rune, "swap");
        }
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, here);
        on(target, () -> {
            target.setFallDistance(0);
            Scheduler.teleport(plugin, target, there);
            warp(player, rune, target, rune.number("swap-damage"));
        });
    }

    void world(Player player, Rune rune, LivingEntity target) {
        Location at = target.getLocation();
        double radius = rune.number("world-radius");
        int beats = Math.clamp(rune.whole("world-time"), 1, 30);
        long end = System.currentTimeMillis() + beats * 1000L;
        fx.carpet("mad", at, (float) radius * 2, () -> System.currentTimeMillis() < end);
        fx.terrain(at, radius, beats * 20);
        fx.sound(at, rune, "world");
        for (int beat = 1; beat <= beats; beat++) Scheduler.runPlayerLater(plugin, player, () -> {
            if (here(player, at)) for (LivingEntity enemy : force.enemies(player, at, radius)) warp(player, rune, enemy, rune.number("world-damage"));
        }, beat * 20L - 10);
    }

    // ------------------------------------------------------------ 운명
    void fate(Player player, Rune rune, LivingEntity target, double dealt, boolean dice) {
        misfortunes.put(target.getUniqueId(), new Misfortune(rune.number("miss"), System.currentTimeMillis() + rune.millis("miss-time")));
        badges.put(target, "unlucky", rune.millis("miss-time"), 0);
        if (roll() < rune.number("crit-chance")) {
            force.damage(player, target, dealt * rune.number("crit-damage") / 100, true);
            on(target, () -> {
                fx.burst("fate", RuneFx.middle(target), 2.4f);
                fx.sound(target.getLocation(), rune, "crit");
            });
        } else on(target, () -> fx.dust(RuneFx.middle(target), FATE, 1f, 6, 0.3));
        if (!dice) return;
        int eye = ThreadLocalRandom.current().nextInt(6);
        on(target, () -> {
            Location at = target.getLocation();
            fx.still("dice", eye, at.clone().add(0, target.getHeight() + 0.9, 0), 1.1f, 24);
            fx.sound(at, rune, "dice");
            double damage = (eye + 1) * rune.number("dice-damage");
            force.damage(player, target, damage, true);
            if (eye < 5) return;
            fx.burst("fate", at.clone().add(0, 1, 0), (float) rune.number("dice-radius") * 1.5f);
            for (LivingEntity enemy : force.enemies(player, at, rune.number("dice-radius"))) if (enemy != target) force.damage(player, enemy, damage, true);
        });
    }

    /** 불운에 걸린 적의 공격이 빗나가는지 */
    boolean misses(LivingEntity attacker, LivingEntity victim) {
        Misfortune own = misfortunes.get(attacker.getUniqueId());
        if (own == null || own.until() < System.currentTimeMillis() || roll() >= own.percent()) return false;
        Location at = RuneFx.middle(victim);
        fx.burst("fate", at, 1.3f);
        fx.dust(at, FATE, 1.1f, 8, 0.4);
        return true;
    }

    void scale(Player player, Rune rune) {
        LivingEntity target = rare.aimed(player, rune.number("scale-range"));
        if (target == null || !combat.take(player, "fate-scale", rune.millis("scale-every"))) return;
        boolean won = roll() < rune.number("scale-chance");
        fx.beam("trail_fate", player.getEyeLocation().subtract(0, 0.3, 0), RuneFx.middle(target), 0.8f);
        fx.sound(player.getLocation(), rune, won ? "win" : "lose");
        if (won) force.heal(player, rune.number("scale-heal"));
        on(target, () -> fx.burst(won ? "fate" : "chaos", RuneFx.middle(target), won ? 3.4f : 1.6f));
        force.damage(player, target, rune.number(won ? "scale-win" : "scale-lose"), true);
    }

    /** 죽을 피해를 확률로 없던 일로 함. 실패해도 쉬는 시간이 돌아 여러 번 맞으며 되풀이할 수 없음 */
    void refuse(Player player, Rune rune, EntityDamageEvent event) {
        if (!rune.has("refuse-chance") || RuneRare.totem(player) || !combat.take(player, "fate-refuse", rune.millis("refuse-every")) || roll() >= rune.number("refuse-chance")) return;
        event.setCancelled(true);
        player.setNoDamageTicks(Math.max(player.getNoDamageTicks(), 10));
        fx.burst("fate", player.getLocation().add(0, 1, 0), 4f);
        fx.particles(player.getLocation().add(0, 1, 0), "totem_of_undying", 30, 0.5);
        fx.sound(player.getLocation(), rune, "refuse");
    }

    // ------------------------------------------------------------ 정리
    /** 앞 전투의 자리로 돌아가지 않게 함 */
    void calm(UUID id) { pasts.remove(id); }

    void died(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        pasts.remove(id);
        charms.remove(id);
        misfortunes.remove(id);
    }

    void prune() {
        long now = System.currentTimeMillis();
        charms.values().removeIf(charm -> charm.until() < now);
        misfortunes.values().removeIf(own -> own.until() < now);
    }
}
