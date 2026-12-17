package io.github.lumpq.darkforest.api;

import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.api.EnchantApi;
import io.github.lumpq.darkforest.enchant.api.event.EnchantLockedEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRollEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRolledEvent;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.ForceStat;
import io.github.lumpq.darkforest.force.api.event.ForceEnhanceEvent;
import io.github.lumpq.darkforest.force.api.event.ForceEnhancedEvent;
import io.github.lumpq.darkforest.force.lore.LoreContext;
import io.github.lumpq.darkforest.force.lore.LoreRenderer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Compile-time smoke check for the legacy add-on surface exposed by this module. */
final class LegacyAddonCompileSurfaceTest {
    @Test
    void legacyApiTypesAreAvailable() {
        assertNotNull(ForceApi.class);
        assertNotNull(EnchantApi.class);
        assertNotNull(ForceStat.class);
        assertNotNull(ForceEnhanceEvent.class);
        assertNotNull(EnchantRollEvent.class);
    }
    void register(Plugin owner, ForceStat stat, ForceSkill skill, CostType cost, LoreContext context, LoreRenderer.Section section, ItemStack item) {
        ForceApi.registerStat(stat);
        ForceApi.registerSkill(skill);
        ForceApi.registerCostType(cost);
        ForceApi.registerLorePlaceholder(owner, "sample", ignored -> context.value() + "");
        ForceApi.registerLoreSection(owner, "sample", section);
        EnchantApi.roll(item);
    }

    void events(ForceEnhanceEvent force, ForceEnhancedEvent result, EnchantRollEvent roll, EnchantRolledEvent rolled, EnchantLockedEvent locked) {
        force.getChance();
        result.getResult();
        roll.getCapacity();
        rolled.getResult();
        locked.getEnchantment();
    }
}
