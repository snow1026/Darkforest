package io.github.lumpq.darkforest.force.api.lore;

import io.github.lumpq.darkforest.force.api.ForceRule;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Public extension point for a custom section in the enhancement lore layout. */
public final class LoreRenderer {
    private LoreRenderer() {}

    @FunctionalInterface
    public interface Section {
        List<Component> render(ForceRule rule, int level, ItemStack item);
    }
}
