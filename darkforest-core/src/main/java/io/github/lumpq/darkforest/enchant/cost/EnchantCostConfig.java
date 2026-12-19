package io.github.lumpq.darkforest.enchant.cost;

import io.github.lumpq.darkforest.common.CommonConfig;
import io.github.lumpq.darkforest.common.cost.CostLines;
import io.github.lumpq.darkforest.common.cost.CostSpec;
import io.github.lumpq.darkforest.common.cost.CustomItems;
import io.github.lumpq.darkforest.common.cost.ScaledCost;
import io.github.lumpq.darkforest.enhance.Enhance;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * costs.yml 의 enchant 구역(roll / lock / unlock / lines).
 * 비용 항목·수식·증가 규칙은 enhance 와 같은 io.github.lumpq.darkforest.common.cost 를 사용합니다.
 */
public final class EnchantCostConfig {
    public static final EnchantCostConfig EMPTY = new EnchantCostConfig(ScaledCost.EMPTY, ScaledCost.EMPTY, ScaledCost.EMPTY, CostLines.DEFAULT, null);

    private final ScaledCost roll;
    private final ScaledCost lock;
    private final ScaledCost unlock;
    private final CostLines lines;
    private final Logger log;

    private EnchantCostConfig(ScaledCost roll, ScaledCost lock, ScaledCost unlock, CostLines lines, Logger log) {
        this.roll = roll;
        this.lock = lock;
        this.unlock = unlock;
        this.lines = lines;
        this.log = log;
    }

    public static EnchantCostConfig load(Logger log, ConfigurationSection yaml) {
        return new EnchantCostConfig(
                ScaledCost.parse(yaml.getConfigurationSection("roll"), log, "costs.yml enchant.roll"),
                ScaledCost.parse(yaml.getConfigurationSection("lock"), log, "costs.yml enchant.lock"),
                ScaledCost.parse(yaml.getConfigurationSection("unlock"), log, "costs.yml enchant.unlock"),
                CostLines.parse(CommonConfig.costLines(yaml.getConfigurationSection("lines"))), log);
    }

    public CostLines lines() { return lines; }

    /** 공용 items.yml 의 커스텀 아이템 정의를 공유 */
    private CustomItems items() {
        return Enhance.costs() != null ? Enhance.costs().items() : CustomItems.EMPTY;
    }

    public List<CostSpec> rollCosts(Map<String, Double> vars) {
        return log == null ? List.of() : roll.resolve(vars, items(), log, "costs.yml enchant.roll");
    }

    public List<CostSpec> lockCosts(Map<String, Double> vars) {
        return log == null ? List.of() : lock.resolve(vars, items(), log, "costs.yml enchant.lock");
    }

    public List<CostSpec> unlockCosts(Map<String, Double> vars) {
        return log == null ? List.of() : unlock.resolve(vars, items(), log, "costs.yml enchant.unlock");
    }
}
