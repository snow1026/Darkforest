package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Display;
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
import java.util.function.Consumer;

/** 에픽 속성인 공허(무기)와 창조(갑옷), 그리고 바람과 함께 쓰는 날아가는 참격 */
final class RuneEpic {
    private static final int VOID = 0x3c1a5c, GOLD = 0xffe6a0;

    /** 한 사람이 띄운 창조의 검. 그 사람이 있는 스레드에서만 고침 */
    private static final class Blades {
        final List<ItemDisplay> shown = new ArrayList<>();
        int count;
        long next;
        double angle;
        volatile boolean alive = true;
    }

    /** 창세의 영역 */
    private record Realm(Player owner, Location center, double radius, long until, double reduce) {}

    private final JavaPlugin plugin;
    private final RuneCombat combat;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneStatus status;
    private final RuneBadges badges;
    /** 다음 공격에 바로 절단이 나가는 사람 → 끝나는 시각 */
    private final Map<UUID, Long> primed = new ConcurrentHashMap<>();
    private final Map<UUID, Blades> blades = new ConcurrentHashMap<>();
    private final Map<UUID, Realm> realms = new ConcurrentHashMap<>();

    RuneEpic(JavaPlugin plugin, RuneCombat combat, RuneForce force, RuneFx fx, RuneStatus status, RuneBadges badges) {
        this.plugin = plugin;
        this.combat = combat;
        this.force = force;
        this.fx = fx;
        this.status = status;
        this.badges = badges;
    }

    // ------------------------------------------------------------ 날아가는 참격
    /** 바라보는 곳으로 적을 꿰뚫으며 날아감. 벽에서 멈추고 같은 적은 한 번만 맞음 */
    void fly(Player player, String name, double range, double speed, float size, int rgb, Consumer<LivingEntity> strike) {
        fly(player, player.getEyeLocation().getDirection(), name, range, speed, size, rgb, ConcurrentHashMap.newKeySet(), strike);
    }

    /**
     * @param done 이미 맞은 적. 참격 여러 개가 함께 쓰면 그 가운데 하나에만 맞음
     * @return 벽에 막히지 않고 날아갈 거리
     */
    double fly(Player player, Vector way, String name, double range, double speed, float size, int rgb, Set<UUID> done, Consumer<LivingEntity> strike) {
        Location eye = player.getEyeLocation().setDirection(way);
        RayTraceResult wall = player.getWorld().rayTraceBlocks(eye, way, range, FluidCollisionMode.NEVER, true);
        double reach = wall == null ? range : wall.getHitPosition().distance(eye.toVector());
        Location at = eye.clone().add(way.clone().multiply(1.2)).subtract(0, 0.4, 0);
        ItemDisplay shown = fx.sprite(name, at, new Vector3f(size), new Quaternionf().rotateZ((float) Math.toRadians(-18)).rotateX((float) Math.toRadians(62)), Display.Billboard.FIXED);
        boolean[] alive = {true};
        long end = System.currentTimeMillis() + 10_000;
        fx.loop(shown, name, 1, () -> alive[0] && System.currentTimeMillis() < end);
        travel(player, at, way, 1.2, reach, Math.max(0.3, speed), size, rgb, shown, alive, done, strike);
        return reach;
    }

    private void travel(Player player, Location at, Vector way, double gone, double reach, double speed, float size, int rgb, ItemDisplay shown, boolean[] alive, Set<UUID> done, Consumer<LivingEntity> strike) {
        if (player.isDead() || player.getWorld() != at.getWorld()) {
            alive[0] = false;
            return;
        }
        // 빠르게 날아가도 사이의 적을 건너뛰지 않도록 이번에 갈 길의 가운데를 봄
        Location middle = at.clone().add(way.clone().multiply(speed / 2));
        for (LivingEntity enemy : force.enemies(player, middle, size * 0.5 + speed / 2 + 1)) {
            Vector to = RuneFx.middle(enemy).toVector().subtract(at.toVector());
            double along = Math.clamp(to.dot(way), 0, speed);
            if (to.subtract(way.clone().multiply(along)).length() <= size * 0.42 + enemy.getWidth() / 2 && done.add(enemy.getUniqueId())) strike.accept(enemy);
        }
        fx.dust(at, rgb, 1.1f, 3, size * 0.2);
        if (gone + speed >= reach) {
            fx.dust(at, rgb, 1.4f, 14, size * 0.25);
            alive[0] = false;
            return;
        }
        Location next = at.clone().add(way.clone().multiply(speed));
        fx.move(shown, next);
        Scheduler.runPlayerLater(plugin, player, () -> travel(player, next, way, gone + speed, reach, speed, size, rgb, shown, alive, done, strike), 1);
    }

    /** 전력질주가 시작될 때 */
    void gale(Player player, Rune rune) {
        fx.sound(player.getLocation(), rune, "gale");
        fly(player, "cut_wind", rune.number("gale-range"), rune.number("gale-speed"), (float) Math.clamp(rune.number("gale-size"), 0.5, 10), 0xc8fff0,
                enemy -> force.damage(player, enemy, rune.number("gale-damage"), true, hit -> force.push(hit, player.getLocation(), 0.4, 0.15)));
    }

    // ------------------------------------------------------------ 공허
    /** 공허 도약을 한 뒤라 다음 공격이 바로 절단인지 */
    boolean primed(Player player) { return primed.getOrDefault(player.getUniqueId(), 0L) > System.currentTimeMillis(); }

    void sever(Player player, Rune rune) {
        primed.remove(player.getUniqueId());
        badges.remove(player.getUniqueId(), "primed");
        fx.sound(player.getLocation(), rune, "sever");
        boolean[] opened = {false};
        fly(player, "cut_void", rune.number("sever-range"), rune.number("sever-speed"), (float) Math.clamp(rune.number("sever-size"), 0.5, 10), VOID, enemy -> {
            // 처음 맞은 적의 자리에만 균열이 열림
            if (rune.has("rift-damage") && !opened[0]) {
                opened[0] = true;
                rift(player, rune, enemy.getLocation());
            }
            force.damage(player, enemy, rune.number("sever-damage"), true, hit -> {
                fx.burst("void", RuneFx.middle(hit), 1.8f);
                if (rune.has("execute-below")) execute(player, rune, hit);
            });
        });
    }

    /** 체력이 얼마 남지 않은 적을 소멸시킴. 보스와, 남은 체력이 너무 많은 적은 제외 */
    private void execute(Player player, Rune rune, LivingEntity target) {
        AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
        double left = target.getHealth() + target.getAbsorptionAmount();
        if (target instanceof Boss || max == null || left > max.getValue() * rune.number("execute-below") / 100 || left > rune.number("execute-max")) return;
        fx.burst("void", RuneFx.middle(target), 3.6f);
        fx.sound(target.getLocation(), rune, "execute");
        force.finish(player, target);
    }

    private void rift(Player player, Rune rune, Location at) {
        double radius = rune.number("rift-radius");
        long end = System.currentTimeMillis() + rune.millis("rift-time");
        Location middle = at.clone().add(0, 1, 0);
        fx.linger("rift", middle, (float) radius, () -> System.currentTimeMillis() < end);
        fx.sound(at, rune, "rift");
        int beats = Math.clamp(Math.round(rune.number("rift-time")), 1, 30);
        for (int beat = 1; beat <= beats; beat++) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.isDead() || player.getWorld() != at.getWorld()) return;
            fx.dust(middle, VOID, 1.4f, 16, radius * 0.4);
            for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("rift-damage"), true, hit -> {
                force.push(hit, at, -0.15, 0);
                badges.put(hit, "hollow", 1100, 0);
            });
        }, beat * 20L - 10);
    }

    /** 공허 도약을 한 뒤 */
    void leapt(Player player, Rune rune, Location from) {
        if (rune.has("rift-damage")) rift(player, rune, from);
        primed.put(player.getUniqueId(), System.currentTimeMillis() + rune.millis("blink-ready"));
        badges.put(player, "primed", rune.millis("blink-ready"), 0);
    }

    // ------------------------------------------------------------ 창조
    /** 전투 중에 0.5초마다 */
    void sustain(Player player, Worn worn) {
        Rune rune = worn.top();
        if (worn.has("shield") && combat.take(player, "creation-shield", rune.millis("shield-every"))) {
            force.absorb(player, worn.sum("shield"), rune.ticks("shield-time"));
            fx.burst("creation", player.getLocation().add(0, 1, 0), 2.2f);
            fx.sound(player.getLocation(), rune, "shield");
        }
        if (!worn.has("blade-damage")) return;
        long now = System.currentTimeMillis();
        Blades own = blades.computeIfAbsent(player.getUniqueId(), ignored -> {
            Blades fresh = new Blades();
            fresh.next = now + rune.millis("blade-every");
            return fresh;
        });
        if (own.count == 0 && own.shown.isEmpty() && own.angle == 0) orbit(player, own);
        if (now < own.next || own.count >= limit(worn)) return;
        own.next = now + rune.millis("blade-every");
        forge(player, rune, own, 1);
    }

    /** 새긴 부위마다 하나씩 */
    private static int limit(Worn worn) { return (int) Math.min(12, worn.pieces().stream().filter(rune -> rune.has("blade-damage")).count()); }

    private void forge(Player player, Rune rune, Blades own, int count) {
        for (int i = 0; i < count; i++) {
            own.count++;
            ItemDisplay blade = fx.sprite("blade", player.getLocation().add(0, 1.4, 0), new Vector3f(0.75f), new Quaternionf(), Display.Billboard.VERTICAL);
            if (blade != null) own.shown.add(blade);
        }
        badges.put(player, "blades", 600_000, own.count);
        fx.sound(player.getLocation(), rune, "forge");
    }

    /** 검이 둘레를 돌게 함. 전투가 끝나면 사라짐 */
    private void orbit(Player player, Blades own) {
        own.angle += 0.22;
        if (!own.alive || player.isDead() || combat.fighting(player) == 0) {
            scatter(player.getUniqueId(), own);
            return;
        }
        Location center = player.getLocation().add(0, 1.35, 0);
        center.setYaw(0);
        center.setPitch(0);
        for (int i = 0; i < own.shown.size(); i++) {
            double angle = own.angle + Math.PI * 2 * i / own.shown.size();
            fx.move(own.shown.get(i), center.clone().add(Math.cos(angle) * 1.15, Math.sin(own.angle * 1.7 + i) * 0.12, Math.sin(angle) * 1.15));
        }
        Scheduler.runPlayerLater(plugin, player, () -> orbit(player, own), 2);
    }

    private void scatter(UUID id, Blades own) {
        own.alive = false;
        blades.remove(id, own);
        badges.remove(id, "blades");
        for (ItemDisplay blade : own.shown) Scheduler.runOwned(plugin, blade, blade::remove);
        own.shown.clear();
    }

    /** 맞을 때마다 떠 있는 검 하나가 때린 적에게 날아감 */
    void struck(Player player, Worn worn, LivingEntity target) {
        Blades own = blades.get(player.getUniqueId());
        if (own == null || own.count == 0 || !worn.has("blade-damage")) return;
        own.count--;
        Location from = player.getLocation().add(0, 1.6, 0);
        if (!own.shown.isEmpty()) {
            ItemDisplay blade = own.shown.removeLast();
            from = blade.getLocation();
            Scheduler.runOwned(plugin, blade, blade::remove);
        }
        if (own.count == 0) badges.remove(player.getUniqueId(), "blades");
        else badges.put(player, "blades", 600_000, own.count);
        Rune rune = worn.top();
        fx.chase(target, from, "blade", GOLD, 0.7, 0.1, () -> {
            fx.burst("creation", RuneFx.middle(target), 1.4f);
            fx.sound(target.getLocation(), rune, "blade");
            force.damage(player, target, rune.number("blade-damage"), true);
        });
    }

    /** 체력이 낮아지면 몸을 다시 빚음 */
    void remake(Player player, Worn worn, double left) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        Rune rune = worn.top();
        if (left <= 0 || !worn.has("remake-heal") || max == null || left > max.getValue() * rune.number("remake-below") / 100 || !combat.take(player, "creation-remake", rune.millis("remake-every"))) return;
        double heal = worn.sum("remake-heal");
        Scheduler.runEntity(plugin, player, () -> { // 지금 피해가 들어간 뒤
            if (player.isDead()) return;
            force.heal(player, heal);
            for (int i = 0; i < 10; i++) force.wash(player);
            Blades own = blades.get(player.getUniqueId());
            if (own != null && own.alive) forge(player, rune, own, Math.max(0, limit(worn) - own.count));
            fx.burst("creation", player.getLocation().add(0, 1, 0), 4f);
            fx.dust(player.getLocation().add(0, 1, 0), GOLD, 1.5f, 40, 0.6);
            fx.sound(player.getLocation(), rune, "remake");
        });
    }

    /** 창세의 영역을 펼침. 나와 같은 가문은 지키고 적은 느려짐 */
    void realm(Player player, Worn worn) {
        Rune rune = worn.top();
        if (!combat.take(player, "creation-realm", rune.millis("realm-every"))) return;
        Location center = player.getLocation();
        double radius = rune.number("realm-radius"), heal = worn.sum("realm-heal"), slow = Math.min(100, worn.sum("realm-slow"));
        long end = System.currentTimeMillis() + rune.millis("realm-time");
        realms.put(player.getUniqueId(), new Realm(player, center, radius, end, worn.sum("realm-reduce")));
        fx.carpet("genesis", center, (float) radius * 2, () -> System.currentTimeMillis() < end);
        fx.burst("creation", center.clone().add(0, 1.2, 0), 6f);
        fx.sound(center, rune, "realm");
        for (int tick = 0; tick < rune.ticks("realm-time"); tick += 10) Scheduler.runPlayerLater(plugin, player, () -> {
            if (player.getWorld() != center.getWorld()) return;
            fx.dust(center.clone().add(0, 0.6, 0), GOLD, 1.2f, 14, radius * 0.45);
            for (var entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) if (entity instanceof Player ally && force.allied(player, ally) && ally.getLocation().distanceSquared(center) <= radius * radius) Scheduler.runEntity(plugin, ally, () -> {
                force.heal(ally, heal / 2);
                badges.put(ally, "realm", 700, 0);
            });
            for (LivingEntity enemy : force.enemies(player, center, radius)) Scheduler.runEntity(plugin, enemy, () -> {
                status.change(enemy, Attribute.MOVEMENT_SPEED, "creation_slow", Operation.MULTIPLY_SCALAR_1, -slow / 100, 15);
                badges.put(enemy, "hollow", 700, 0);
            });
        }, 1L + tick);
    }

    /** @return 영역 안에서 줄어드는 피해(%) */
    double reduce(Player player) {
        double best = 0;
        for (Realm realm : realms.values()) if (realm.until() > System.currentTimeMillis() && realm.center().getWorld() == player.getWorld() && realm.center().distanceSquared(player.getLocation()) <= realm.radius() * realm.radius() && force.allied(realm.owner(), player)) best = Math.max(best, realm.reduce());
        return best;
    }

    // ------------------------------------------------------------ 정리
    void quit(Player player) {
        primed.remove(player.getUniqueId());
        realms.remove(player.getUniqueId());
        Blades own = blades.get(player.getUniqueId());
        if (own != null) scatter(player.getUniqueId(), own);
    }

    void prune() {
        long now = System.currentTimeMillis();
        primed.values().removeIf(until -> until < now);
        realms.values().removeIf(realm -> realm.until() < now);
    }

    void shutdown() { for (Player player : Bukkit.getOnlinePlayers()) try { quit(player); } catch (RuntimeException ignored) { } } // Folia에서는 서버가 지움
}
