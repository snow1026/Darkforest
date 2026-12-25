package io.github.lumpq.darkforest.core.enchant.cost;

import io.github.lumpq.darkforest.core.common.CommonConfig;
import io.github.lumpq.darkforest.core.cost.CostLines;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.cost.CustomItems;
import io.github.lumpq.darkforest.core.cost.ScaledCost;
import io.github.lumpq.darkforest.cost.CostRegistry;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * items.yml 의 enchant 구역(roll / lock / unlock / lines).
 * 비용 항목·수식·증가 규칙은 enhance 와 같은 io.github.lumpq.darkforest.api.common.cost 를 사용합니다.
 */
public final class EnchantCostConfig {
    public static final EnchantCostConfig EMPTY = new EnchantCostConfig(ScaledCost.EMPTY, ScaledCost.EMPTY, ScaledCost.EMPTY,
            CostLines.DEFAULT, null, null, null);

    private final ScaledCost roll;
    private final ScaledCost lock;
    private final ScaledCost unlock;
    private final CostLines lines;
    private final Logger log;
    private final CostRegistry registry;
    private final CustomItems items;

    private EnchantCostConfig(ScaledCost roll, ScaledCost lock, ScaledCost unlock, CostLines lines,
                              Logger log, CostRegistry registry, CustomItems items) {
        this.roll = roll;
        this.lock = lock;
        this.unlock = unlock;
        this.lines = lines;
        this.log = log;
        this.registry = registry;
        this.items = items;
    }

    public static EnchantCostConfig load(Logger log, ConfigurationSection yaml, CommonConfig commonConfig,
                                         CostRegistry registry, CustomItems items) {
        return new EnchantCostConfig(
                ScaledCost.parse(yaml.getConfigurationSection("roll"), log, "items.yml enchant.roll"),
                ScaledCost.parse(yaml.getConfigurationSection("lock"), log, "items.yml enchant.lock"),
                ScaledCost.parse(yaml.getConfigurationSection("unlock"), log, "items.yml enchant.unlock"),
                CostLines.parse(commonConfig.costLines(yaml.getConfigurationSection("lines"))), log, registry, items);
    }

    public CostLines lines() { return lines; }

    /** 공용 items.yml 의 커스텀 아이템 정의를 공유 */
    private CustomItems items() {
        return items != null ? items : CustomItems.EMPTY;
    }

    public List<CostSpec> rollCosts(Map<String, Double> vars) {
        return log == null ? List.of() : roll.resolve(vars, items(), log, "items.yml enchant.roll", registry);
    }

    public List<CostSpec> lockCosts(Map<String, Double> vars) {
        return log == null ? List.of() : lock.resolve(vars, items(), log, "items.yml enchant.lock", registry);
    }

    public List<CostSpec> unlockCosts(Map<String, Double> vars) {
        return log == null ? List.of() : unlock.resolve(vars, items(), log, "items.yml enchant.unlock", registry);
    }
}
