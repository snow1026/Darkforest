package io.github.lumpq.darkforest.force.api;

import org.bukkit.Material;

import java.util.List;
import java.util.regex.Pattern;

/** Public, immutable summary of an enhancement item group. */
public record ForceRule(String name, List<String> patterns, List<String> excludes, int maxLevel) {
    public ForceRule {
        patterns = List.copyOf(patterns);
        excludes = List.copyOf(excludes);
    }

    public ForceRule(String name, int maxLevel) {
        this(name, List.of(), List.of(), maxLevel);
    }

    public boolean matches(Material material) {
        String materialName = material.name();
        boolean included = patterns.isEmpty()
                || patterns.stream().anyMatch(pattern -> Pattern.matches(pattern, materialName));
        return included && excludes.stream().noneMatch(pattern -> Pattern.matches(pattern, materialName));
    }
}
