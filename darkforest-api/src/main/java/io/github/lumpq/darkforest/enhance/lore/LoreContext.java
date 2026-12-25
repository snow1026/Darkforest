package io.github.lumpq.darkforest.enhance.lore;

import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.EnhanceRule;
import org.bukkit.inventory.ItemStack;

/** Context provided when rendering an effect's lore. */
public record LoreContext(EnhanceRule rule, int level, int max, ItemStack item, EnhanceEffect effect, Binding binding, Active active) {
    public boolean locked() { return active == null; }

    public int required() { return binding.minLevelFor(max); }

    public LoreSpec spec() { return binding.lore(); }

    public double rawValue() {
        if (active != null) return active.value();
        return binding.curve().at(Math.max(1, required()), max);
    }

    public double value() { return rawValue() * spec().scaleOrOne(); }
}
