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
import io.github.lumpq.darkforest.enhance.api.EnhanceApi;
import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.AttributeMod;
import io.github.lumpq.darkforest.enhance.api.Binding;
import io.github.lumpq.darkforest.enhance.api.Curve;
import io.github.lumpq.darkforest.enhance.api.EnhanceChance;
import io.github.lumpq.darkforest.enhance.api.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.api.EnhanceResult;
import io.github.lumpq.darkforest.enhance.api.EnhanceRule;
import io.github.lumpq.darkforest.enhance.api.EnhanceRuntime;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.api.EnhanceStat;
import io.github.lumpq.darkforest.enhance.api.LaunchInfo;
import io.github.lumpq.darkforest.enhance.api.event.EnhanceEvent;
import io.github.lumpq.darkforest.enhance.api.event.EnhancedEvent;
import io.github.lumpq.darkforest.enhance.api.lore.LoreRenderer;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Compile-time smoke check that add-ons can use the published API artifact alone. */
final class EnhanceAddonCompileSurfaceTest {
    @Test
    void stableApiTypesAreAvailableWithoutCoreClasses() {
        assertNotNull(DarkforestApi.class);
        assertNotNull(EnhanceApi.class);
        assertNotNull(EnchantApi.class);
    }

    DarkforestApi.RollResult roll(ItemStack item) {
        return EnchantApi.roll(item);
    }


    int enhanceLevel(ItemStack item) {
        return EnhanceApi.getLevel(item);
    }

    int enhanceLevel(DarkforestApi.EnhanceAccess enhance, ItemStack item) {
        return enhance.level(item);
    }

    void extensionContracts(Plugin owner, EnhanceStat stat, EnhanceSkill skill, EnhanceEffect effect,
                            CostType costType, CostEntry costEntry, CostItems items, CostContext costContext,
                            CostItems.Def itemDefinition,
                            EnhanceRule rule, EnhanceChance chance, EnhanceResult result, Active active, Binding binding,
                            Curve curve, AttributeMod attributeMod, LaunchInfo launchInfo, EnhanceRuntime runtime,
                            LoreContext loreContext, LoreSpec loreSpec, LoreRenderer.Section loreSection, EnhanceEvent beforeEnhance,
                            EnhancedEvent afterEnhance, EnchantRollEvent beforeRoll, EnchantRolledEvent afterRoll,
                            EnchantLockEvent beforeLock, EnchantLockedEvent afterLock, ItemStack item) {
        EnhanceApi.registerStat(stat);
        EnhanceApi.registerSkill(skill);
        EnhanceApi.unregister(effect);
        EnhanceApi.registerCostType(costType);
        EnhanceApi.registerLorePlaceholder(owner, "sample", ignored -> "");
        EnhanceApi.registerLoreSection(owner, "sample", loreSection);
        EnhanceApi.equipped(null).stream().map(EnhanceApi.Equipped::rule).toList();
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
        beforeEnhance.getChance();
        afterEnhance.getResult();
        beforeRoll.getCapacity();
        afterRoll.getResult();
        beforeLock.getEnchantment();
        afterLock.isLocked();
        EnchantApi.roll(item);
    }
}
