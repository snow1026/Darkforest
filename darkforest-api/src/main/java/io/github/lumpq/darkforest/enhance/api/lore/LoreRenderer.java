package io.github.lumpq.darkforest.enhance.api.lore;

import io.github.lumpq.darkforest.enhance.api.EnhanceRule;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Public extension point for a custom section in the enhancement lore layout. */
public final class LoreRenderer {
    private LoreRenderer() {}

    @FunctionalInterface
    public interface Section {
        List<Component> render(EnhanceRule rule, int level, ItemStack item);
    }
}
