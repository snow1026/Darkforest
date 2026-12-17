package io.github.lumpq.darkforest.force.lore;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.ForceEffect;
import io.github.lumpq.darkforest.force.api.ForceRule;
import org.bukkit.inventory.ItemStack;

/** Context provided when rendering an effect's lore. */
public record LoreContext(ForceRule rule, int level, int max, ItemStack item,
                          ForceEffect effect, Binding binding, Active active) {
    public boolean locked() { return active == null; }

    public int required() { return binding.minLevelFor(max); }

    public LoreSpec spec() { return binding.lore(); }

    public double rawValue() {
        if (active != null) return active.value();
        return binding.curve().at(Math.max(1, required()), max);
    }

    public double value() { return rawValue() * spec().scaleOrOne(); }
}