package io.github.lumpq.darkforest.bootstrap;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.cost.ExpCostType;
import io.github.lumpq.darkforest.core.cost.FoodCostType;
import io.github.lumpq.darkforest.core.cost.HealthCostType;
import io.github.lumpq.darkforest.core.cost.ItemCostType;
import io.github.lumpq.darkforest.core.cost.MoneyCostType;
import io.github.lumpq.darkforest.core.enhance.skill.*;
import io.github.lumpq.darkforest.core.enhance.stat.AttributeStat;
import io.github.lumpq.darkforest.core.enhance.stat.DamageStat;
import io.github.lumpq.darkforest.core.enhance.stat.ProjectileCountStat;
import io.github.lumpq.darkforest.cost.CostRegistry;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import org.bukkit.plugin.Plugin;

/** 내장 비용 종류, 능력치, 특수 능력을 등록합니다. 사용 여부는 registry.yml 에서 설정합니다. */
final class BuiltinEffects {
    private BuiltinEffects() {}

    static void register(DarkforestImpl darkforest) {
        Plugin plugin = darkforest.plugin();

        // 세부 설정은 costs.yml
        CostRegistry costs = darkforest.costs();
        costs.register(new ItemCostType(plugin));
        costs.register(new ExpCostType(plugin, ExpCostType.Unit.LEVEL));
        costs.register(new ExpCostType(plugin, ExpCostType.Unit.POINTS));
        costs.register(new FoodCostType(plugin));
        costs.register(new HealthCostType(plugin));
        costs.register(new MoneyCostType(plugin));

        // 세부 설정은 enhance/attributes/<id>.yml
        EnhanceApi enhance = darkforest.enhance();
        enhance.registerStat(new AttributeStat(plugin, "attack-speed", "attack_speed", AttributeStat.Mode.PERCENT));
        enhance.registerStat(new DamageStat(plugin));
        enhance.registerStat(new AttributeStat(plugin, "mining-efficiency", "block_break_speed", AttributeStat.Mode.PERCENT));
        enhance.registerStat(new ProjectileCountStat(plugin));
        enhance.registerStat(new AttributeStat(plugin, "max-health", "max_health", AttributeStat.Mode.FLAT));
        enhance.registerStat(new AttributeStat(plugin, "armor", "armor", AttributeStat.Mode.FLAT));
        enhance.registerStat(new AttributeStat(plugin, "move-speed", "movement_speed", AttributeStat.Mode.PERCENT));

        // 세부 설정은 enhance/skills/<id>.yml
        enhance.registerSkill(new IgnoreInvulnerabilitySkill(plugin));
        enhance.registerSkill(new ShieldSkill(plugin, "shield-delete", ShieldSkill.Action.DELETE));
        enhance.registerSkill(new ShieldSkill(plugin, "shield-break", ShieldSkill.Action.BREAK));
        enhance.registerSkill(new ArmorIgnoreSkill(plugin));
        enhance.registerSkill(new StunSkill(plugin));
        enhance.registerSkill(new DoubleDropSkill(plugin));
        enhance.registerSkill(new AutoPickupSkill(plugin));
        enhance.registerSkill(new ThunderStrikeSkill(plugin));
        enhance.registerSkill(new DamageImmunitySkill(plugin));
        enhance.registerSkill(new DamageReductionSkill(plugin));
        enhance.registerSkill(new ThornsSkill(plugin));
        enhance.registerSkill(new DoubleJumpSkill(plugin));
        enhance.registerSkill(new UnbreakableSkill(plugin));
        enhance.registerSkill(new LifeStealSkill(plugin));
    }
}
