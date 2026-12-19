package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;

/** 피해 감소: 장비를 장착한 엔티티(말/앵무조개 갑옷이면 탈것 자신)가 받는 모든 피해를 percent % 줄임 */
public final class DamageReductionSkill extends EnhanceSkill implements Listener {
    public DamageReductionSkill(Plugin plugin) { super(plugin, "damage-reduction"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) { return e.getDouble("percent", 0); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity entity)) return;
        double pct = 0;
        for (Active a : activeOn(entity)) pct += a.settings(Double.class);
        if (pct <= 0) return;
        e.setDamage(e.getDamage() * Math.max(0, 1.0 - pct / 100.0));
    }
}
