package io.github.lumpq.darkforest.force.api;

import org.bukkit.Material;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import io.github.lumpq.darkforest.force.lore.LoreContext;
import net.kyori.adventure.text.Component;

import java.util.List;

/** Runtime services supplied by the Darkforest engine to API extension types. */
public interface ForceRuntime {
    boolean isActive();

    ForceRule ruleOf(ItemStack item);

    int level(ItemStack item);

    ForceRule ruleByName(String group);

    int maxLevel();

    LaunchInfo launchInfo(Projectile projectile);

    EquipmentSlot naturalSlot(Material material);

    List<Component> defaultLoreLines(ForceEffect effect, LoreContext context);

    static void install(ForceRuntime runtime) {
        Holder.runtime = java.util.Objects.requireNonNull(runtime);
    }

    static ForceRuntime current() {
        ForceRuntime runtime = Holder.runtime;
        if (runtime == null) throw new IllegalStateException("Darkforest force runtime is not initialized");
        return runtime;
    }

    final class Holder {
        private static volatile ForceRuntime runtime;

        private Holder() {}
    }
}
