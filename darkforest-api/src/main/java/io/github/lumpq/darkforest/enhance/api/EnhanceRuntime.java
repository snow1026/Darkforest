package io.github.lumpq.darkforest.enhance.api;

import org.bukkit.Material;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import net.kyori.adventure.text.Component;

import java.util.List;

/** Runtime services supplied by the Darkforest engine to API extension types. */
public interface EnhanceRuntime {
    boolean isActive();

    EnhanceRule ruleOf(ItemStack item);

    int level(ItemStack item);

    EnhanceRule ruleByName(String group);

    int maxLevel();

    LaunchInfo launchInfo(Projectile projectile);

    EquipmentSlot naturalSlot(Material material);

    List<Component> defaultLoreLines(EnhanceEffect effect, LoreContext context);

    static void install(EnhanceRuntime runtime) {
        Holder.runtime = java.util.Objects.requireNonNull(runtime);
    }

    static EnhanceRuntime current() {
        EnhanceRuntime runtime = Holder.runtime;
        if (runtime == null) throw new IllegalStateException("Darkforest enhance runtime is not initialized");
        return runtime;
    }

    final class Holder {
        private static volatile EnhanceRuntime runtime;

        private Holder() {}
    }
}
