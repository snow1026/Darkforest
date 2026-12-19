package io.github.lumpq.darkforest.enhance.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/** An enhancement stat that accumulates a value as its level increases. */
public abstract class EnhanceStat extends EnhanceEffect {
    protected EnhanceStat(Plugin owner, String id) { super(owner, id); }

    @Override public final String folder() { return "attributes"; }

    public String bucket(Binding binding) { return ""; }

    public void apply(LivingEntity entity, Map<String, Double> totals) {}

    public void tagProjectile(Projectile projectile, ItemStack weapon) {}

    public void onLaunch(LivingEntity shooter, Projectile projectile, ItemStack weapon) {}

    public List<AttributeMod> vanillaMods(Active active) { return List.of(); }
}
