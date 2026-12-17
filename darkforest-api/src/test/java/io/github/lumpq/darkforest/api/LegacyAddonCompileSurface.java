package io.github.lumpq.darkforest.api;

import io.github.lumpq.darkforest.common.cost.CostContext;
import io.github.lumpq.darkforest.common.cost.CostEntry;
import io.github.lumpq.darkforest.common.cost.CostItems;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.api.EnchantApi;
import io.github.lumpq.darkforest.enchant.api.event.EnchantLockEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantLockedEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRollEvent;
import io.github.lumpq.darkforest.enchant.api.event.EnchantRolledEvent;
import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.AttributeMod;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.Curve;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceChance;
import io.github.lumpq.darkforest.force.api.ForceEffect;
import io.github.lumpq.darkforest.force.api.ForceResult;
import io.github.lumpq.darkforest.force.api.ForceRule;
import io.github.lumpq.darkforest.force.api.ForceRuntime;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.ForceStat;
import io.github.lumpq.darkforest.force.api.LaunchInfo;
import io.github.lumpq.darkforest.force.api.event.ForceEnhanceEvent;
import io.github.lumpq.darkforest.force.api.event.ForceEnhancedEvent;
import io.github.lumpq.darkforest.force.api.lore.LoreRenderer;
import io.github.lumpq.darkforest.force.lore.LoreContext;
import io.github.lumpq.darkforest.force.lore.LoreSpec;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Compile-time smoke check that add-ons can use the published API artifact alone. */
final class LegacyAddonCompileSurfaceTest {
    @Test
    void stableApiTypesAreAvailableWithoutCoreClasses() {
        assertNotNull(DarkforestApi.class);
        assertNotNull(ForceApi.class);
        assertNotNull(EnchantApi.class);
    }

    DarkforestApi.RollResult roll(ItemStack item) {
        return EnchantApi.roll(item);
    }

    int forceLevel(ItemStack item) {
        return ForceApi.getLevel(item);
    }

    void extensionContracts(Plugin owner, ForceStat stat, ForceSkill skill, ForceEffect effect,
                            CostType costType, CostEntry costEntry, CostItems items, CostContext costContext,
                            CostItems.Def itemDefinition,
                            ForceRule rule, ForceChance chance, ForceResult result, Active active, Binding binding,
                            Curve curve, AttributeMod attributeMod, LaunchInfo launchInfo, ForceRuntime runtime,
                            LoreContext loreContext, LoreSpec loreSpec, LoreRenderer.Section loreSection, ForceEnhanceEvent beforeForce,
                            ForceEnhancedEvent afterForce, EnchantRollEvent beforeRoll, EnchantRolledEvent afterRoll,
                            EnchantLockEvent beforeLock, EnchantLockedEvent afterLock, ItemStack item) {
        ForceApi.registerStat(stat);
        ForceApi.registerSkill(skill);
        ForceApi.unregister(effect);
        ForceApi.registerCostType(costType);
        ForceApi.registerLorePlaceholder(owner, "sample", ignored -> "");
        ForceApi.registerLoreSection(owner, "sample", loreSection);
        ForceApi.equipped(null).stream().map(ForceApi.Equipped::rule).toList();
        costType.parse(null, items);
        costEntry.has(costContext);
        itemDefinition.id();
        chance.fail();
        result.name();
        active.settings(Object.class);
        binding.allows(null, null);
        curve.at(1, 1);
        attributeMod.attribute();
        launchInfo.extra();
        runtime.isActive();
        loreContext.value();
        loreSpec.shown();
        beforeForce.getChance();
        afterForce.getResult();
        beforeRoll.getCapacity();
        afterRoll.getResult();
        beforeLock.getEnchantment();
        afterLock.isLocked();
        EnchantApi.roll(item);
    }
}
