package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.Plugin;

/** 방어력 무시: 바닐라 방어력 공식으로 "방어력 - amount" 였다면 받았을 피해에 맞게 기본 피해를 보정 (근사) */
public final class ArmorIgnoreSkill extends EnhanceSkill implements Listener {
    public ArmorIgnoreSkill(Plugin plugin) { super(plugin, "armor-ignore"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) { return e.getDouble("amount", 0); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim)) return;
        Active a = attackerActive(e.getDamager());
        if (a == null) return;
        double amount = a.settings(Double.class);
        if (amount <= 0) return;

        AttributeInstance armorAttr = victim.getAttribute(Attribute.ARMOR);
        if (armorAttr == null) return;
        double armor = armorAttr.getValue();
        if (armor <= 0) return;
        AttributeInstance toughAttr = victim.getAttribute(Attribute.ARMOR_TOUGHNESS);
        double tough = toughAttr != null ? toughAttr.getValue() : 0;

        double base = e.getDamage();
        double f0 = 1.0 - reduction(armor, tough, base);
        double f1 = 1.0 - reduction(Math.max(0, armor - amount), tough, base);
        if (f0 <= 0) return;
        e.setDamage(base * f1 / f0);
    }

    private static double reduction(double armor, double toughness, double damage) {
        double value = Math.max(armor / 5.0, armor - damage / (2.0 + toughness / 4.0));
        return Math.min(20.0, value) / 25.0;
    }
}
