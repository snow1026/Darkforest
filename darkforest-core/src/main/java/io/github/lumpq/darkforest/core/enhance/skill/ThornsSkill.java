package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.enhance.Active;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;

/** 가시: 근접 공격을 받으면 받은 피해의 percent % 를 공격자에게 반사 (서로 반사하는 무한 반복 방지 포함) */
public final class ThornsSkill extends BaseSkill implements Listener {
    private final ThreadLocal<Boolean> reflecting = ThreadLocal.withInitial(() -> false);

    public ThornsSkill(Plugin plugin) { super(plugin, "thorns"); }

    @Override
    public Object parseSettings(ConfigurationSection e) { return e.getDouble("percent", 0); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (reflecting.get() || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        if (!(e.getDamager() instanceof LivingEntity attacker)) return;

        double pct = 0;
        for (Active a : activeOn(victim)) pct += a.settings(Double.class);
        if (pct <= 0) return;
        double dmg = e.getFinalDamage() * pct / 100.0;
        if (dmg <= 0) return;

        reflecting.set(true);
        try {
            attacker.damage(dmg, victim);
        } finally {
            reflecting.set(false);
        }
    }
}
