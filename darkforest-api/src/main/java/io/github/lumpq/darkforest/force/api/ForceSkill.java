package io.github.lumpq.darkforest.force.api;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** An enhancement skill, active at its configured level (maximum by default). */
public abstract class ForceSkill extends ForceEffect {
    protected ForceSkill(Plugin owner, String id) { super(owner, id); }

    @Override public final String folder() { return "skills"; }

    @Override protected int defaultMinLevel() { return -1; }

    protected final Active mainHand(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return null;
        ItemStack item = equipment.getItemInMainHand();
        Active active = active(item);
        return active != null && active.binding().allows(EquipmentSlot.HAND, item.getType()) ? active : null;
    }

    protected final Active projectile(Projectile projectile) {
        LaunchInfo info = ForceRuntime.current().launchInfo(projectile);
        if (info == null || !info.skills().contains(id())) return null;
        return activeForGroup(info.group(), info.level());
    }

    protected final Active attackerActive(Entity damager) {
        if (damager instanceof Projectile projectile) return projectile(projectile);
        if (damager instanceof LivingEntity living) return mainHand(living);
        return null;
    }
}
