package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** 피 룬: 때린 적의 심장에서 날아오는 피, 흡혈 표식, 정신집중하는 동안 꽂는 촉수 */
final class RuneBlood {
    private static final int RED = 0xb0101c;

    /** @param target 표식을 받은 뒤 죽었으면 null */
    private record Mark(LivingEntity target, long until) {}

    /** 정신집중 한 번. 그 사람이 있는 스레드에서만 고침 */
    private static final class Focus {
        volatile Rune rune;
        volatile boolean alive = true;
        final Map<UUID, Tentacle> tentacles = new LinkedHashMap<>();
        long drained;
    }

    /** 적 하나에게 꽂은 촉수. 옆에서도 보이도록 그림 두 장을 엇갈려 놓음 */
    private static final class Tentacle {
        final LivingEntity target;
        volatile boolean alive = true;
        ItemDisplay flat, upright;

        Tentacle(LivingEntity target) { this.target = target; }
    }

    private final JavaPlugin plugin;
    private final RuneForce force;
    private final RuneFx fx;
    private final Map<UUID, Map<UUID, Mark>> marks = new ConcurrentHashMap<>();
    private final Map<UUID, Focus> focused = new ConcurrentHashMap<>();

    RuneBlood(JavaPlugin plugin, RuneForce force, RuneFx fx) {
        this.plugin = plugin;
        this.force = force;
        this.fx = fx;
    }

    /** 공격이 맞았을 때 */
    void struck(Player player, Rune rune, LivingEntity target, double dealt) {
        Location heart = RuneFx.middle(target).add(0, target.getHeight() * 0.15, 0);
        fly(player, rune, heart, dealt * rune.number("steal") / 100);
        if (rune.has("marks")) mark(player, rune, target);
    }

    // ------------------------------------------------------------ 날아오는 피
    /** 적의 심장에서 나와 닿을 때까지 쫓아가고, 닿으면 회복 */
    private void fly(Player player, Rune rune, Location heart, double heal) {
        if (heal <= 0) return;
        fx.dust(heart, RED, 1.2f, 8, 0.2);
        ItemDisplay shown = fx.sprite("orb", heart, new Vector3f(0.8f), new Quaternionf(), Display.Billboard.CENTER);
        long[] seen = {System.currentTimeMillis()};
        fx.loop(shown, "orb", 2, () -> System.currentTimeMillis() - seen[0] < 1000); // 도착했거나 주인이 나가 더 움직이지 않으면 사라짐
        chase(player, rune, heart, heal, Math.max(0.1, rune.number("blood-speed")), shown, seen);
    }

    private void chase(Player player, Rune rune, Location at, double heal, double speed, ItemDisplay shown, long[] seen) {
        Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.isDead()) {
                vanish(shown);
                return;
            }
            Location goal = player.getLocation().add(0, player.getHeight() * 0.6, 0);
            Vector way = goal.getWorld() == at.getWorld() ? goal.toVector().subtract(at.toVector()) : new Vector(); // 다른 월드로 가면 바로 도착
            if (way.length() <= Math.max(0.5, speed)) {
                vanish(shown);
                force.heal(player, heal);
                fx.dust(goal, RED, 1f, 10, 0.3);
                fx.particles(goal.clone().add(0, 0.6, 0), "heart", 1, 0.2);
                fx.sound(goal, rune, "heal");
                return;
            }
            Location next = at.clone().add(way.normalize().multiply(speed));
            seen[0] = System.currentTimeMillis();
            fx.move(shown, next);
            fx.dust(at, RED, 0.9f, 2, 0.05);
            chase(player, rune, next, heal, speed + Math.max(0.01, rune.number("blood-boost")), shown, seen); // 점점 빨라져 아무리 빨리 달아나도 따라잡음
        }, 1);
    }

    private void vanish(ItemDisplay shown) { if (shown != null) Scheduler.runOwned(plugin, shown, shown::remove); }

    // ------------------------------------------------------------ 흡혈 표식
    private void mark(Player player, Rune rune, LivingEntity target) {
        long now = System.currentTimeMillis();
        Map<UUID, Mark> own = marks.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        own.values().removeIf(mark -> mark.until() < now);
        boolean fresh = own.put(target.getUniqueId(), new Mark(target, now + rune.millis("mark-time"))) == null;
        if (fresh) {
            fx.burst("mark", target.getLocation().add(0, target.getHeight() + 0.6, 0), 1.3f);
            fx.sound(target.getLocation(), rune, "mark");
        }
        if (own.size() < Math.max(1, rune.whole("marks"))) return;
        List<Mark> all = List.copyOf(own.values());
        own.clear();
        fx.sound(player.getLocation(), rune, "burst");
        for (Mark mark : all) {
            LivingEntity marked = mark.target();
            if (marked == null || !marked.isValid()) continue;
            Scheduler.runEntity(plugin, marked, () -> {
                if (marked.getWorld() != player.getWorld()) return;
                Location heart = RuneFx.middle(marked);
                fx.burst("blood", heart, 2.6f);
                force.damage(player, marked, rune.number("burst-damage"), true, hit -> { }, took -> fly(player, rune, heart, took * rune.number("burst-heal") / 100));
            });
        }
    }

    /** 표식을 받고 죽은 적도 수에는 계속 들어감 */
    void died(LivingEntity entity) { marks.values().forEach(own -> own.computeIfPresent(entity.getUniqueId(), (id, mark) -> new Mark(null, mark.until()))); }

    // ------------------------------------------------------------ 정신집중
    /** @return 정신집중으로 줄어드는 피해(%) */
    double reduce(Player player) {
        Focus focus = focused.get(player.getUniqueId());
        return focus == null ? 0 : focus.rune.number("focus-reduce");
    }

    /** @param held 아직 정신집중할 수 있으면 손에 든 피 룬, 아니면 null */
    void focus(Player player, Rune rune, Supplier<Rune> held) {
        Focus focus = new Focus();
        focus.rune = rune;
        if (focused.putIfAbsent(player.getUniqueId(), focus) != null) return;
        fx.ground("mark", player.getLocation(), 3.2f);
        fx.sound(player.getLocation(), rune, "focus");
        hold(player, focus, held);
    }

    private void hold(Player player, Focus focus, Supplier<Rune> held) {
        Rune rune = player.isDead() ? null : held.get();
        if (rune == null || !focus.alive || !rune.has("focus-reduce")) {
            release(player, focus);
            return;
        }
        focus.rune = rune;
        double radius = rune.number("drain-radius");
        focus.tentacles.values().removeIf(tentacle -> {
            LivingEntity target = tentacle.target;
            if (target.isValid() && !target.isDead() && target.getWorld() == player.getWorld() && target.getLocation().distanceSquared(player.getLocation()) <= radius * radius && force.harmable(player, target)) return false;
            tentacle.alive = false;
            return true;
        });
        int most = Math.clamp(rune.whole("drain-targets"), 0, 20);
        if (focus.tentacles.size() < most) for (LivingEntity enemy : force.enemies(player, player.getLocation(), radius)) {
            if (focus.tentacles.size() >= most) break;
            if (!focus.tentacles.containsKey(enemy.getUniqueId())) focus.tentacles.put(enemy.getUniqueId(), pierce(player, focus, rune, enemy));
        }
        Location chest = player.getLocation().add(0, player.getHeight() * 0.55, 0);
        for (Tentacle tentacle : focus.tentacles.values()) {
            Location end = RuneFx.middle(tentacle.target);
            fx.stretch(tentacle.flat, chest, end, 1.1f, 0);
            fx.stretch(tentacle.upright, chest, end, 1.1f, Math.PI / 2);
            fx.dust(end, RED, 0.9f, 1, 0.15);
        }
        long now = System.currentTimeMillis();
        if (now - focus.drained >= Math.max(100, rune.millis("drain-every")) && !focus.tentacles.isEmpty()) {
            focus.drained = now;
            fx.sound(player.getLocation(), rune, "drain");
            for (Tentacle tentacle : List.copyOf(focus.tentacles.values())) force.damage(player, tentacle.target, rune.number("drain-damage"), true, hit -> { },
                    took -> Scheduler.runEntity(plugin, player, () -> {
                        force.heal(player, rune.number("drain-heal"));
                        fx.dust(chest, RED, 1f, 5, 0.25);
                    }));
        }
        Scheduler.runPlayerLater(plugin, player, () -> hold(player, focus, held), 2);
    }

    private Tentacle pierce(Player player, Focus focus, Rune rune, LivingEntity enemy) {
        Tentacle tentacle = new Tentacle(enemy);
        Location at = player.getLocation().add(0, player.getHeight() * 0.55, 0);
        at.setYaw(0);
        at.setPitch(0);
        tentacle.flat = fx.sprite("tentacle", at, new Vector3f(0.1f), new Quaternionf(), Display.Billboard.FIXED);
        tentacle.upright = fx.sprite("tentacle", at, new Vector3f(0.1f), new Quaternionf(), Display.Billboard.FIXED);
        for (ItemDisplay part : new ItemDisplay[] {tentacle.flat, tentacle.upright}) fx.loop(part, "tentacle", 2, () -> tentacle.alive && focus.alive && player.isOnline());
        fx.sound(enemy.getLocation(), rune, "pierce");
        return tentacle;
    }

    private void release(Player player, Focus focus) {
        focus.alive = false;
        focused.remove(player.getUniqueId(), focus);
        focus.tentacles.clear();
    }

    // ------------------------------------------------------------ 정리
    void quit(Player player) {
        marks.remove(player.getUniqueId());
        Focus focus = focused.remove(player.getUniqueId());
        if (focus != null) focus.alive = false;
    }

    void prune() {
        long now = System.currentTimeMillis();
        marks.values().forEach(own -> own.values().removeIf(mark -> mark.until() < now));
        marks.values().removeIf(Map::isEmpty);
    }

    void shutdown() { for (Focus focus : focused.values()) focus.alive = false; }
}
