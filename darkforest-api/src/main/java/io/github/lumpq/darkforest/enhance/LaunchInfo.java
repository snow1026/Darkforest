package io.github.lumpq.darkforest.enhance;

import java.util.Set;

/**
 * 투사체를 발사한 순간의 강화 정보입니다. 발사 후 무기를 바꿔도 달라지지 않습니다.
 *
 * @param group 무기의 강화 그룹
 * @param level 무기의 강화 단계
 * @param skills 켜져 있던 특수 능력 ID
 * @param extra 능력으로 추가된 투사체면 {@code true}
 */
public record LaunchInfo(String group, int level, Set<String> skills, boolean extra) {}
