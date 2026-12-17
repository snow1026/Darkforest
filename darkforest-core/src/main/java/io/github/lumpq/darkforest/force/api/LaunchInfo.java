package io.github.lumpq.darkforest.force.api;

import java.util.Set;

/** 투사체에 기록된 발사 당시 정보 */
public record LaunchInfo(String group, int level, Set<String> skills, boolean extra) {}
