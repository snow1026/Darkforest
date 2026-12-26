package io.github.lumpq.darkforest.rune;

import java.util.Locale;

/** 룬의 등급입니다. 낮은 것부터 순서대로이며, 속성마다 쓸 수 있는 등급은 {@link RuneElement#grades()}입니다. */
@SuppressWarnings("unused")
public enum RuneGrade {
    /** 일반 */
    COMMON,
    /** 희귀 */
    RARE,
    /** 에픽 */
    EPIC,
    /** 전설 */
    LEGENDARY,
    /** 신화 */
    MYTHIC,
    /** 창세 */
    GENESIS;

    /** @return {@code runes.yml}에서 쓰는 소문자 이름 */
    public String key() { return name().toLowerCase(Locale.ROOT); }
}
