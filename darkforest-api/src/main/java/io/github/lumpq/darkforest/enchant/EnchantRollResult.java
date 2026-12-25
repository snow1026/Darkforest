package io.github.lumpq.darkforest.enchant;

import java.util.List;

/**
 * 랜덤 인챈트를 한 번 굴린 결과입니다.
 *
 * @param added 새로 붙은 인챈트
 * @param curses 새로 붙은 저주
 * @param grew 인챈트 슬롯이 늘었으면 {@code true}
 * @param capacityBefore 굴리기 전 슬롯 수
 * @param capacityAfter 굴린 뒤 슬롯 수
 */
public record EnchantRollResult(List<AppliedEnchantment> added, List<AppliedEnchantment> curses, boolean grew,
                                int capacityBefore, int capacityAfter) {
    public EnchantRollResult {
        added = List.copyOf(added);
        curses = List.copyOf(curses);
    }
}
