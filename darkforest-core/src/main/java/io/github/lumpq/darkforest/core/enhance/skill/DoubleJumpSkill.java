package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.enhance.Active;
import org.bukkit.GameMode;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 날기(이중 점프): 점프 입력(PlayerInputEvent)으로 공중에서 점프를 다시 누른 것을 감지해 Vector 로 돌진.
 * 한 번 공중에 뜰 때 1회만 사용 가능, 착지하면 초기화. 피해를 입으면 damage-lock-ticks 동안 사용 불가.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DoubleJumpSkill extends BaseSkill implements Listener {
    private record Settings(double power, double vertical, int cooldown, int damageLock, String sound, boolean resetFall) {}

    private final Map<UUID, Boolean> lastJump = new ConcurrentHashMap<>();
    private final Set<UUID> airUsed = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Integer> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> lockedUntil = new ConcurrentHashMap<>();

    public DoubleJumpSkill(Plugin plugin) { super(plugin, "double-jump"); }

    @Override
    public Object parseSettings(ConfigurationSection e) {
        return new Settings(e.getDouble("power", 1.2), e.getDouble("vertical", 0.45),
                e.getInt("cooldown-ticks", 20), e.getInt("damage-lock-ticks", 30),
                e.getString("sound", ""), e.getBoolean("reset-fall-distance", false));
    }

    @EventHandler
    public void onInput(PlayerInputEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        boolean jump = e.getInput().isJump();
        boolean was = lastJump.getOrDefault(id, false);
        lastJump.put(id, jump);
        if (!jump || was) return;                       // 새로 눌렀을 때만
        if (isOnGround(p)) {                             // 지상 점프 = 첫 번째 점프
            airUsed.remove(id);
            return;
        }
        tryDash(p);
    }

    private void tryDash(Player p) {
        GameMode gm = p.getGameMode();
        if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) return;
        if (p.isFlying() || p.isGliding() || p.isSwimming() || p.isInsideVehicle()) return;

        UUID id = p.getUniqueId();
        if (airUsed.contains(id)) return;
        Active a = firstActive(p);
        if (a == null) return;
        Settings s = a.settings(Settings.class);

        int now = Scheduler.currentTick();
        if (now < cooldownUntil.getOrDefault(id, 0) || now < lockedUntil.getOrDefault(id, 0)) return;

        Vector dir = p.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() > 1e-6) dir.normalize().multiply(s.power());
        dir.setY(s.vertical());
        p.setVelocity(dir);
        if (s.resetFall()) p.setFallDistance(0);

        airUsed.add(id);
        cooldownUntil.put(id, now + s.cooldown());
        if (s.sound() != null && !s.sound().isBlank()) {
            p.getWorld().playSound(p.getLocation(), s.sound(), SoundCategory.PLAYERS, 1f, 1f);
        }
    }

    private Active firstActive(Player p) {
        List<Active> list = activeOn(p);
        return list.isEmpty() ? null : list.getFirst();
    }

    // 착지하면 다시 사용 가능
    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (airUsed.isEmpty()) return;
        Player p = e.getPlayer();
        if (isOnGround(p)) airUsed.remove(p.getUniqueId());
    }

    private static boolean isOnGround(Entity entity) {
        return entity.isOnGround();
    }

    // 피해를 입으면 일정 시간 사용 불가
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        Active a = firstActive(p);
        if (a == null) return;
        lockedUntil.put(p.getUniqueId(), Scheduler.currentTick() + a.settings(Settings.class).damageLock());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastJump.remove(id);
        airUsed.remove(id);
        cooldownUntil.remove(id);
        lockedUntil.remove(id);
    }

    @Override
    public void onUnload() {
        lastJump.clear();
        airUsed.clear();
        cooldownUntil.clear();
        lockedUntil.clear();
    }
}
