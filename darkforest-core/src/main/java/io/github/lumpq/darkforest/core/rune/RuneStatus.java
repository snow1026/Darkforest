package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.enhance.stat.AttributeStat;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 룬 때문에 잠시 걸린 상태: 속성 변화, 되풀이되는 피해와 회복, 행동 불가, 치유 감소 */
final class RuneStatus implements Listener {
    private record Change(Attribute attribute, int until) {}
    private record Cut(double percent, int until) {}

    /** 되풀이되는 일. 다시 걸면 시간과 내용만 바뀌고 박자는 이어짐 */
    static final class Loop {
        private volatile int until;
        private volatile Consumer<LivingEntity> action;
        /** 겹겹이 쌓이는 효과의 겹 수 */
        volatile int stacks;
    }

    private final JavaPlugin plugin;
    private final Map<UUID, Map<NamespacedKey, Change>> changes = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Loop>> loops = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> held = new ConcurrentHashMap<>();
    private final Map<UUID, Cut> cuts = new ConcurrentHashMap<>();
    /** 주는 피해가 줄어든 정도. 이름마다 하나씩이고 가장 큰 것만 적용 */
    private final Map<UUID, Map<String, Cut>> dulled = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> sealed = new ConcurrentHashMap<>();

    RuneStatus(JavaPlugin plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------ 속성
    /** 정해진 시간 동안 속성을 바꿈. 같은 이름으로 다시 걸면 새 값과 시간으로 바뀜 */
    void change(LivingEntity entity, Attribute attribute, String name, Operation operation, double amount, int ticks) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null || amount == 0 || ticks <= 0) return;
        NamespacedKey key = new NamespacedKey(plugin, "rune_" + name);
        changes.computeIfAbsent(entity.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(key, new Change(attribute, Scheduler.currentTick() + ticks));
        AttributeStat.setModifier(instance, key, operation, amount);
        Scheduler.runEntityLater(plugin, entity, () -> expire(entity, key), ticks + 1L);
    }

    /** @return 그 이름으로 줄여 둔 양. 줄이지 않았으면 0 */
    double amount(LivingEntity entity, Attribute attribute, String name) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) for (var modifier : instance.getModifiers()) if (modifier.getKey().equals(new NamespacedKey(plugin, "rune_" + name))) return -modifier.getAmount();
        return 0;
    }

    private void expire(LivingEntity entity, NamespacedKey key) {
        Map<NamespacedKey, Change> own = changes.get(entity.getUniqueId());
        Change change = own == null ? null : own.get(key);
        if (change == null) return;
        int left = change.until() - Scheduler.currentTick();
        if (left > 0) { // 그사이 다시 걸림. 서버가 느려 덜 지났을 때를 위해 다시 확인
            Scheduler.runEntityLater(plugin, entity, () -> expire(entity, key), left);
            return;
        }
        own.remove(key);
        reset(entity, change.attribute(), key);
    }

    private static void reset(LivingEntity entity, Attribute attribute, NamespacedKey key) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) AttributeStat.setModifier(instance, key, Operation.ADD_NUMBER, 0);
    }

    // ------------------------------------------------------------ 되풀이
    /** interval 마다 action 을 되풀이. 이미 돌고 있으면 시간만 다시 시작 */
    Loop loop(LivingEntity entity, String name, int interval, int ticks, Consumer<LivingEntity> action) {
        Map<String, Loop> own = loops.computeIfAbsent(entity.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        Loop before = own.get(name);
        int until = Scheduler.currentTick() + ticks;
        if (before != null && before.until >= Scheduler.currentTick()) {
            before.until = until;
            before.action = action;
            return before;
        }
        Loop loop = new Loop();
        loop.until = until;
        loop.action = action;
        own.put(name, loop);
        again(entity, name, loop, interval);
        return loop;
    }

    /** @return 돌고 있지 않으면 null */
    Loop running(LivingEntity entity, String name) {
        Map<String, Loop> own = loops.get(entity.getUniqueId());
        Loop loop = own == null ? null : own.get(name);
        return loop != null && loop.until >= Scheduler.currentTick() ? loop : null;
    }

    void stop(LivingEntity entity, String name) {
        Map<String, Loop> own = loops.get(entity.getUniqueId());
        if (own != null) own.remove(name);
    }

    private void again(LivingEntity entity, String name, Loop loop, int interval) {
        Scheduler.runEntityLater(plugin, entity, () -> {
            Map<String, Loop> own = loops.get(entity.getUniqueId());
            if (own == null || own.get(name) != loop) return;
            // 마지막 박자는 끝나는 때와 겹치므로 조금 늦어도 셈
            if (entity.isDead() || Scheduler.currentTick() > loop.until + interval / 2) {
                own.remove(name);
                return;
            }
            loop.action.accept(entity);
            again(entity, name, loop, interval);
        }, interval);
    }

    // ------------------------------------------------------------ 행동 불가와 치유 감소
    /** 움직이지도 행동하지도 못하게 함. 더 오래 남은 것이 있으면 그대로 */
    void hold(LivingEntity entity, int ticks) {
        if (ticks <= 0) return;
        int until = held.merge(entity.getUniqueId(), Scheduler.currentTick() + ticks, Math::max);
        int left = until - Scheduler.currentTick();
        root(entity, left);
        change(entity, Attribute.JUMP_STRENGTH, "hold_jump", Operation.MULTIPLY_SCALAR_1, -1, left);
    }

    /** 걷지만 못하게 함 */
    void root(LivingEntity entity, int ticks) { change(entity, Attribute.MOVEMENT_SPEED, "hold", Operation.MULTIPLY_SCALAR_1, -1, ticks); }

    boolean held(Entity entity) {
        Integer until = held.get(entity.getUniqueId());
        if (until == null) return false;
        if (Scheduler.currentTick() < until) return true;
        held.remove(entity.getUniqueId(), until);
        return false;
    }

    void cutHealing(LivingEntity entity, double percent, int ticks) { cuts.put(entity.getUniqueId(), new Cut(Math.clamp(percent, 0, 100), Scheduler.currentTick() + ticks)); }

    /** @return 회복량에 곱할 값 */
    double healing(LivingEntity entity) {
        Cut cut = cuts.get(entity.getUniqueId());
        return cut == null || cut.until() < Scheduler.currentTick() ? 1 : 1 - cut.percent() / 100;
    }

    // ------------------------------------------------------------ 약해짐과 봉인
    /** 주는 피해를 percent% 줄임. 근접, 화살, 몬스터의 공격 모두 */
    void dull(LivingEntity entity, String name, double percent, int ticks) {
        if (percent > 0 && ticks > 0) dulled.computeIfAbsent(entity.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(name, new Cut(Math.clamp(percent, 0, 90), Scheduler.currentTick() + ticks));
    }

    /** @return 주는 피해에 곱할 값 */
    double might(Entity entity) {
        Map<String, Cut> own = dulled.get(entity.getUniqueId());
        int now = Scheduler.currentTick();
        return own == null ? 1 : 1 - own.values().stream().filter(cut -> cut.until() >= now).mapToDouble(Cut::percent).max().orElse(0) / 100;
    }

    /** 지닌 룬이 모두 멈춤 */
    void seal(LivingEntity entity, int ticks) { if (ticks > 0) sealed.merge(entity.getUniqueId(), Scheduler.currentTick() + ticks, Math::max); }

    boolean sealed(Entity entity) { return !sealed.isEmpty() && sealed.getOrDefault(entity.getUniqueId(), 0) > Scheduler.currentTick(); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof LivingEntity living && healing(living) < 1) event.setAmount(event.getAmount() * healing(living));
    }

    private void block(Entity entity, Cancellable event) {
        if (!held.isEmpty() && held(entity)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getCause() == DamageCause.ENTITY_ATTACK || event.getCause() == DamageCause.ENTITY_SWEEP_ATTACK) block(event.getDamager(), event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) { block(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) { block(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) { block(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) { block(event.getEntity(), event); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile shot = event.getEntity();
        if (shot.getShooter() instanceof Entity shooter) block(shooter, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) { block(event.getPlayer(), event); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) { block(event.getPlayer(), event); }

    // ------------------------------------------------------------ 정리
    /** 속성 변화가 저장되는 플랫폼에서 걸린 채로 저장되지 않게 함 */
    void clear(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        Map<NamespacedKey, Change> own = changes.remove(id);
        if (own != null) own.forEach((key, change) -> reset(entity, change.attribute(), key));
        loops.remove(id);
        held.remove(id);
        cuts.remove(id);
        dulled.remove(id);
        sealed.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { clear(event.getPlayer()); }

    @EventHandler
    public void onDeath(EntityDeathEvent event) { clear(event.getEntity()); }

    @EventHandler
    public void onUnload(EntitiesUnloadEvent event) {
        if (changes.isEmpty() && loops.isEmpty()) return;
        for (Entity entity : event.getEntities()) if (entity instanceof LivingEntity living) clear(living);
    }

    /** 죽거나 내려가지 않고 사라진 엔티티의 기록까지 지움 */
    void prune() {
        int now = Scheduler.currentTick();
        held.values().removeIf(until -> until < now);
        cuts.values().removeIf(cut -> cut.until() < now);
        dulled.values().forEach(own -> own.values().removeIf(cut -> cut.until() < now));
        dulled.values().removeIf(Map::isEmpty);
        sealed.values().removeIf(until -> until < now);
        loops.values().forEach(own -> own.values().removeIf(loop -> loop.until + 200 < now));
        loops.values().removeIf(Map::isEmpty);
        changes.values().forEach(own -> own.values().removeIf(change -> change.until() + 12000 < now));
        changes.values().removeIf(Map::isEmpty);
    }

    void shutdown() {
        for (UUID id : List.copyOf(changes.keySet())) {
            Entity entity = id == null ? null : Bukkit.getEntity(id);
            if (entity instanceof LivingEntity living && (living instanceof Player || living.isValid())) clear(living);
        }
    }
}
