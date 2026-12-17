package io.github.lumpq.darkforest.force.api;

import java.util.Set;

/** Enhancement state captured when a projectile was launched. */
public record LaunchInfo(String group, int level, Set<String> skills, boolean extra) {}
