package io.github.lumpq.darkforest.enhance.api;

import java.util.Set;

/** Enhancement state captured when a projectile was launched. */
public record LaunchInfo(String group, int level, Set<String> skills, boolean extra) {}
