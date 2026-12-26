package io.github.lumpq.darkforest.rune;

import java.time.Duration;

/**
 * 룬 때문에 엔티티에 걸린 상태입니다. HUD와 머리 위의 아이콘으로 보이는 것과 같습니다.
 *
 * @param id 상태 ID. 예) {@code burn}, {@code venom}, {@code sealed}
 * @param remaining 남은 시간
 * @param stacks 겹 수. 겹치지 않는 상태면 0
 * @param harmful 해로운 상태면 {@code true}
 */
public record RuneStatus(String id, Duration remaining, int stacks, boolean harmful) {}
