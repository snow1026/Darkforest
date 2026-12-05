package io.github.lumpq.darkforest.force.cost;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/**
 * 강화 비용 종류. ForceApi.registerCostType 으로 등록하면 costs.yml 에서 type: <id> 로 사용할 수 있습니다.
 */
public interface ForceCostType {
    String id();

    Plugin owner();

    /** costs.yml 의 항목 하나를 읽어 CostEntry 를 만듭니다. 설정이 잘못되면 IllegalArgumentException */
    CostEntry parse(ConfigurationSection entry, CustomItems items);
}
