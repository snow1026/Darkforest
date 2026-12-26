package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 갑옷에 새기는 권능 속성: 질서, 생명. 수치는 새긴 부위만큼 더해짐 */
final class RuneLaw {
    private static final int ORDER = 0xf4ecc8, LIFE = 0x7cf08a, DEATH = 0x3a2a3c;

    /** 같은 적에게 거듭 맞은 횟수 */
    private record Law(int stacks, long until) {}

    private final JavaPlugin plugin;
    private final RuneCombat combat;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneStatus status;
    private final RuneBadges badges;
    /** 맞은 사람 → 때린 적 */
    private final Map<UUID, Map<UUID, Law>> laws = new ConcurrentHashMap<>();

    RuneLaw(JavaPlugin plugin, RuneCombat combat, RuneForce force, RuneFx fx, RuneStatus status, RuneBadges badges) {
        this.plugin = plugin;
        this.combat = combat;
        this.force = force;
        this.fx = fx;
        this.status = status;
        this.badges = badges;
    }

    private void on(LivingEntity target, Runnable action) { Scheduler.runEntity(plugin, target, () -> { if (!target.isDead()) action.run(); }); }

    // ------------------------------------------------------------ 질서
    private int stacks(Player player, UUID attacker) {
        Law law = laws.getOrDefault(player.getUniqueId(), Map.of()).get(attacker);
        return law == null || law.until() < System.currentTimeMillis() ? 0 : law.stacks();
    }

    /** @return 이 적에게 거듭 맞아 줄어드는 피해(%) */
    double reduce(Player player, Worn worn, Entity attacker) { return stacks(player, attacker.getUniqueId()) * worn.sum("law-reduce"); }

    void struck(Player player, Worn worn, LivingEntity attacker, boolean judged) {
        Rune rune = worn.top();
        int stacks = Math.min(Math.max(1, rune.whole("law-stacks")), stacks(player, attacker.getUniqueId()) + 1);
        laws.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(attacker.getUniqueId(), new Law(stacks, System.currentTimeMillis() + rune.millis("law-time")));
        badges.put(player, "law", rune.millis("law-time"), stacks);
        fx.dust(player.getLocation().add(0, 1, 0), ORDER, 1f, 3 + stacks, 0.4);
        if (!judged || !force.harmable(player, attacker)) return;
        force.damage(player, attacker, worn.sum("judge-damage"), true);
        on(attacker, () -> {
            fx.rise("judge", attacker.getLocation(), 2.6f, 5f);
            fx.sound(attacker.getLocation(), rune, "judge");
            seal(attacker, rune.ticks("seal"));
        });
    }

    private void seal(LivingEntity target, int ticks) {
        status.seal(target, ticks);
        badges.put(target, "sealed", ticks * 50L, 0);
    }

    /** 한 번에 잃는 체력을 정해진 만큼까지로 줄임 */
    void cap(Player player, Worn worn, EntityDamageEvent event) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || !full(worn, "cap")) return;
        double most = max.getValue() * worn.top().number("cap") / 100;
        if (most <= 0 || event.getFinalDamage() <= most) return;
        for (int i = 0; i < 4 && event.getFinalDamage() > most + 1e-3; i++) event.setDamage(event.getDamage() * most / event.getFinalDamage());
        fx.burst("order", player.getLocation().add(0, 1, 0), 2.2f);
        fx.sound(player.getLocation(), worn.top(), "cap");
    }

    /** 부위를 충분히 새겼는지. skill-pieces 만큼의 부위가 그 효과를 가져야 함 */
    static boolean full(Worn worn, String key) {
        String skill = key.contains("-") ? key.substring(0, key.indexOf('-')) : key;
        return worn.has(key) && worn.pieces().stream().filter(rune -> rune.has(key)).count() >= worn.top().whole(skill + "-pieces");
    }

    void court(Player player, Worn worn) {
        Rune rune = worn.top();
        if (!combat.take(player, "order-court", rune.millis("court-every"))) return;
        Location center = player.getLocation();
        double radius = rune.number("court-radius"), weaken = worn.sum("court-weaken");
        long end = System.currentTimeMillis() + rune.millis("court-time");
        fx.carpet("court", center, (float) radius * 2, () -> System.currentTimeMillis() < end);
        fx.burst("order", center.clone().add(0, 1.2, 0), 6f);
        fx.sound(center, rune, "court");
        for (int tick = 0; tick < rune.ticks("court-time"); tick += 10) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.getWorld() != center.getWorld()) return;
            fx.dust(center.clone().add(0, 0.6, 0), ORDER, 1.2f, 14, radius * 0.45);
            for (LivingEntity enemy : force.enemies(player, center, radius)) on(enemy, () -> {
                seal(enemy, 15);
                status.dull(enemy, "order", weaken, 15);
            });
        }, 1L + tick);
    }

    // ------------------------------------------------------------ 생명
    /** 전투 중에 0.5초마다 */
    void sustain(Player player, Worn worn) {
        Rune rune = worn.top();
        double vital = worn.sum("vital");
        status.change(player, Attribute.MAX_HEALTH, "vital", Operation.ADD_NUMBER, vital, 30);
        if (combat.take(player, "life-vital", 30_000)) force.heal(player, vital); // 늘어난 만큼 채워 줌. 전투를 껐다 켜며 되풀이할 수 없음
        if (player.getHealth() < max(player) && combat.take(player, "life-seed", rune.millis("seed-every"))) {
            force.heal(player, worn.sum("seed-heal"));
            fx.burst("life", player.getLocation().add(0, 1, 0), 2f);
            fx.particles(player.getLocation().add(0, 1, 0), "happy_villager", 8, 0.4);
            fx.sound(player.getLocation(), rune, "seed");
        }
        if (worn.has("spirit-damage") && combat.take(player, "life-spirit", rune.millis("spirit-every"))) spirit(player, worn);
    }

    private static double max(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20 : max.getValue();
    }

    /** 어깨 위를 따라다니며 1초마다 가까운 적의 생명을 가져오는 정령 */
    private void spirit(Player player, Worn worn) {
        Rune rune = worn.top();
        double power = worn.sum("spirit-damage");
        int time = Math.max(20, rune.ticks("spirit-time"));
        Location at = shoulder(player, 0);
        ItemDisplay shown = fx.sprite("spirit", at, new Vector3f(0.9f), new Quaternionf(), Display.Billboard.CENTER);
        long end = System.currentTimeMillis() + time * 50L;
        boolean[] alive = {true};
        fx.loop(shown, "spirit", 3, () -> alive[0] && System.currentTimeMillis() < end);
        badges.put(player, "spirit", time * 50L, 0);
        fx.sound(at, rune, "birth");
        for (int tick = 0; tick < time; tick += 2) {
            int now = tick;
            Scheduler.runPlayerLater(plugin, player, () -> {
                if (!alive[0] || player.isDead() || player.getWorld() != at.getWorld()) {
                    alive[0] = false;
                    return;
                }
                Location spot = shoulder(player, now);
                fx.move(shown, spot);
                if (now % 20 != 10) return;
                LivingEntity target = force.enemies(player, player.getLocation(), rune.number("spirit-range")).stream().filter(player::hasLineOfSight).findFirst().orElse(null);
                if (target == null) return;
                fx.sound(spot, rune, "spirit");
                fx.chase(target, spot, "leaf", LIFE, 0.8, 0.1, () -> force.damage(player, target, power, true, hit -> Scheduler.runEntity(plugin, player, () -> force.heal(player, power))));
            }, 1L + tick);
        }
    }

    private static Location shoulder(Player player, int tick) {
        Location at = player.getLocation();
        double angle = Math.toRadians(at.getYaw()) + Math.PI * 0.75;
        at.add(Math.cos(angle) * 0.8, 1.9 + Math.sin(tick * 0.15) * 0.15, Math.sin(angle) * 0.8);
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    /** 때린 적의 생명을 지움 */
    void erase(Player player, Worn worn, LivingEntity attacker) {
        if (!force.harmable(player, attacker)) return;
        on(attacker, () -> {
            force.damage(player, attacker, Math.min(worn.top().number("erase-max"), attacker.getHealth() * worn.sum("erase") / 100), true);
            fx.burst("wither", RuneFx.middle(attacker), 2.6f);
            fx.dust(RuneFx.middle(attacker), DEATH, 1.4f, 20, 0.4);
            fx.sound(attacker.getLocation(), worn.top(), "erase");
        });
    }

    void tree(Player player, Worn worn) {
        Rune rune = worn.top();
        if (!combat.take(player, "life-tree", rune.millis("tree-every"))) return;
        Location center = player.getLocation();
        double radius = rune.number("tree-radius"), heal = worn.sum("tree-heal"), drain = worn.sum("tree-drain");
        int beats = Math.clamp(rune.whole("tree-time"), 1, 60);
        long end = System.currentTimeMillis() + beats * 1000L;
        fx.stand("tree", center, 6f, 7f, () -> System.currentTimeMillis() < end);
        fx.carpet("meadow", center, (float) radius * 2, () -> System.currentTimeMillis() < end);
        fx.sound(center, rune, "tree");
        for (int beat = 0; beat < beats; beat++) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.getWorld() != center.getWorld()) return;
            fx.particles(center.clone().add(0, 1.5, 0), "happy_villager", 20, radius * 0.35);
            for (Entity entity : List.copyOf(center.getWorld().getNearbyEntities(center, radius, radius, radius))) if (entity instanceof Player ally && force.allied(player, ally) && ally.getLocation().distanceSquared(center) <= radius * radius) on(ally, () -> {
                force.heal(ally, heal);
                badges.put(ally, "regen", 1200, 0);
            });
            if (!player.isDead()) for (LivingEntity enemy : force.enemies(player, center, radius)) {
                force.damage(player, enemy, drain, true);
                on(enemy, () -> {
                    status.cutHealing(enemy, rune.number("tree-cut"), 25);
                    badges.put(enemy, "sapped", 1200, 0);
                });
            }
        }, 5L + beat * 20L);
    }

    // ------------------------------------------------------------ 정리
    void died(LivingEntity entity) {
        laws.remove(entity.getUniqueId());
        laws.values().forEach(own -> own.remove(entity.getUniqueId()));
    }

    void prune() {
        long now = System.currentTimeMillis();
        laws.values().forEach(own -> own.values().removeIf(law -> law.until() < now));
        laws.values().removeIf(Map::isEmpty);
    }
}
