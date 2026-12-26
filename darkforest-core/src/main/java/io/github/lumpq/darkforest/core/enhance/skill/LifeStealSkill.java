package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.LaunchInfo;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 흡혈: 이 능력이 붙은 무기로 적중시키면 체력을 회복 (고정량 + 가한 피해의 %).
 * 활/쇠뇌/삼지창은 발사 순간 투사체에 기록된 정보를 기준으로 판단합니다.
 */
public final class LifeStealSkill extends BaseSkill implements Listener {
    private enum Victim { ALL, PLAYER, MOB }

    private record Settings(double flat, double percent, double maxPerHit, int cooldown, Victim victim, boolean requireOther, String sound) {}

    private final Map<UUID, Integer> lastHeal = new ConcurrentHashMap<>();

    public LifeStealSkill(Plugin plugin) { super(plugin, "life-steal"); }

    @Override
    public Object parseSettings(ConfigurationSection e) {
        Victim victim;
        try {
            victim = Victim.valueOf(e.getString("victim-type", "ALL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            victim = Victim.ALL;
        }
        return new Settings(e.getDouble("heal-flat", 0), e.getDouble("heal-percent", 0),
                e.getDouble("max-heal-per-hit", 0), e.getInt("cooldown-ticks", 0), victim,
                e.getBoolean("require-other-skill", false), e.getString("sound", ""));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand || e.getCause() == org.bukkit.event.entity.EntityDamageEvent.DamageCause.MAGIC) return;
        Active a = attackerActive(e.getDamager());
        if (a == null) return;

        LivingEntity attacker = null;
        if (e.getDamager() instanceof LivingEntity le) attacker = le;
        else if (e.getDamager() instanceof Projectile p && p.getShooter() instanceof LivingEntity s) attacker = s;
        if (attacker == null || attacker == victim || attacker.isDead()) return;

        Settings s = a.settings(Settings.class);
        if (s.victim() == Victim.PLAYER && !(victim instanceof Player)) return;
        if (s.victim() == Victim.MOB && victim instanceof Player) return;
        if (s.requireOther() && !hasOtherSkill(e.getDamager(), attacker)) return;

        int now = Scheduler.currentTick();
        UUID attackerId = attacker.getUniqueId();
        Integer cooldownUntil = lastHeal.get(attackerId);
        if (cooldownUntil != null && now < cooldownUntil) return;
        if (cooldownUntil != null) lastHeal.remove(attackerId, cooldownUntil);

        double dealt = e.getFinalDamage();
        if (dealt <= 0) return;
        double heal = s.flat() + dealt * s.percent() / 100.0;
        if (s.maxPerHit() > 0) heal = Math.min(heal, s.maxPerHit());
        if (heal <= 0) return;

        AttributeInstance max = attacker.getAttribute(Attribute.MAX_HEALTH);
        double cap = max != null ? max.getValue() : 20.0;
        attacker.setHealth(Math.min(cap, attacker.getHealth() + heal));
        if (s.cooldown() > 0) lastHeal.put(attackerId, now + s.cooldown());
        if (s.sound() != null && !s.sound().isBlank()) {
            attacker.getWorld().playSound(attacker.getLocation(), s.sound(), SoundCategory.PLAYERS, 1f, 1f);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        lastHeal.remove(event.getPlayer().getUniqueId());
    }

    /** 같은 무기에 흡혈 외의 특수 능력이 활성화돼 있는지 */
    private boolean hasOtherSkill(Entity damager, LivingEntity attacker) {
        if (damager instanceof Projectile p) {
            LaunchInfo info = EnhanceApi.get().launchInfo(p);
            return info != null && info.skills().stream().anyMatch(id -> !id.equals(id()));
        }
        if (attacker.getEquipment() == null) return false;
        ItemStack hand = attacker.getEquipment().getItemInMainHand();
        for (EnhanceSkill other : EnhanceApi.get().skills()) {
            if (other != this && other.active(hand) != null) return true;
        }
        return false;
    }

    @Override
    public void onUnload() { lastHeal.clear(); }
}
