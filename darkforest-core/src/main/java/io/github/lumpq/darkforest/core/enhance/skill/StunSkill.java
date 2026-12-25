package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.core.enhance.stat.AttributeStat;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.enhance.Active;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 기절: 한 번에 대상 최대 체력의 damage-percent % 이상 피해를 주면 duration-ticks 동안 기절.
 * 이동속도/점프력 attribute 를 -100% 로 만들어 구현 (포션 효과 미사용).
 */
public final class StunSkill extends BaseSkill implements Listener {
    private record Settings(double percent, int duration) {}

    private final Map<UUID, Integer> until = new ConcurrentHashMap<>();
    private final NamespacedKey speedKey;
    private final NamespacedKey jumpKey;
    private volatile boolean blockActions = true;

    public StunSkill(Plugin plugin) {
        super(plugin, "stun");
        this.speedKey = new NamespacedKey(plugin, "enhance_stun_speed");
        this.jumpKey = new NamespacedKey(plugin, "enhance_stun_jump");
    }

    @Override
    public void onConfigLoad(ConfigurationSection root) { blockActions = root.getBoolean("block-actions", true); }

    @Override
    public Object parseSettings(ConfigurationSection e) {
        return new Settings(e.getDouble("damage-percent", 30), e.getInt("duration-ticks", 20));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        Active a = attackerActive(e.getDamager());
        if (a == null) return;
        Settings s = a.settings(Settings.class);
        AttributeInstance max = victim.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        if (e.getFinalDamage() < max.getValue() * s.percent() / 100.0) return;
        stun(victim, s.duration());
    }

    private void stun(LivingEntity victim, int ticks) {
        int end = Scheduler.currentTick() + ticks;
        until.merge(victim.getUniqueId(), end, Math::max);
        modify(victim, -1.0);
        Scheduler.runEntityLater(owner(), victim, () -> release(victim, false), ticks + 1L);
    }

    /** 기절 중 엔티티가 언로드되면 해제 작업이 실행되지 않으므로 끝난 기록은 여기서 지움 */
    private boolean stunned(UUID id) {
        Integer end = until.get(id);
        if (end == null) return false;
        if (Scheduler.currentTick() <= end) return true;
        until.remove(id);
        return false;
    }

    private void release(LivingEntity victim, boolean immediate) {
        UUID id = victim.getUniqueId();
        Integer end = until.get(id);
        if (end == null) return;
        if (!immediate && Scheduler.currentTick() < end) return;   // 더 늦게 끝나는 기절이 있으면 그 쪽에서 해제
        until.remove(id);
        modify(victim, 0);
    }

    private void modify(LivingEntity v, double amount) {
        AttributeInstance speed = v.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) AttributeStat.setModifier(speed, speedKey, AttributeModifier.Operation.ADD_SCALAR, amount);
        AttributeInstance jump = v.getAttribute(Attribute.JUMP_STRENGTH);
        if (jump != null) AttributeStat.setModifier(jump, jumpKey, AttributeModifier.Operation.ADD_SCALAR, amount);
    }

    // 기절한 상대의 공격/상호작용 차단
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (blockActions && stunned(e.getDamager().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (blockActions && stunned(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    /** 속성 변경이 저장되는 플랫폼에서 기절한 채로 저장되지 않게 함 */
    @EventHandler
    public void onUnload(EntitiesUnloadEvent e) {
        if (until.isEmpty()) return;
        for (Entity entity : e.getEntities()) if (entity instanceof LivingEntity living) release(living, true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { release(e.getPlayer(), true); }

    @EventHandler
    public void onDeath(EntityDeathEvent e) { release(e.getEntity(), true); }

    @Override
    public void onUnload() {
        for (UUID id : new ArrayList<>(until.keySet())) {
            if (Bukkit.getEntity(id) instanceof LivingEntity le) modify(le, 0);
        }
        until.clear();
    }
}
