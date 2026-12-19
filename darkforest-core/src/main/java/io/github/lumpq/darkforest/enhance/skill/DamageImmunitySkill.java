package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.plugin.Plugin;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** 피해 면역: 장착 중 causes 에 해당하는 피해 원인을 무효화 (DamageCause 이름) */
public final class DamageImmunitySkill extends EnhanceSkill implements Listener {
    private record Settings(Set<DamageCause> causes) {}

    public DamageImmunitySkill(Plugin plugin) { super(plugin, "damage-immunity"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) {
        Set<DamageCause> causes = EnumSet.noneOf(DamageCause.class);
        for (String name : e.getStringList("causes")) {
            try {
                causes.add(DamageCause.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                owner().getLogger().warning("[" + id() + "] 알 수 없는 DamageCause: " + name);
            }
        }
        return new Settings(causes);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity entity)) return;
        for (Active a : activeOn(entity)) {
            if (a.settings(Settings.class).causes().contains(e.getCause())) {
                e.setCancelled(true);
                switch (e.getCause()) {
                    case FIRE, FIRE_TICK, LAVA -> entity.setFireTicks(0);
                    default -> { }
                }
                return;
            }
        }
    }
}
