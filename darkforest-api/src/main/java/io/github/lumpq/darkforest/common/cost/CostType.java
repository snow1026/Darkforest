package io.github.lumpq.darkforest.common.cost;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/** A cost implementation that can be registered for enhancement and random enchantment costs. */
public interface CostType {
    String id();

    Plugin owner();

    CostEntry parse(ConfigurationSection entry, CostItems items);
}
