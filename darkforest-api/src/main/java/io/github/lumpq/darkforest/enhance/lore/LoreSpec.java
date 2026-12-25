package io.github.lumpq.darkforest.enhance.lore;

import java.util.List;

/**
 * 효과의 lore 표시 설정입니다. {@code null}인 값은 상위 설정을 따릅니다.
 *
 * @param show 표시 여부
 * @param name 표시 이름(MiniMessage)
 * @param line 해금된 효과의 줄 형식
 * @param lockedLine 해금되지 않은 효과의 줄 형식
 * @param unit 수치 뒤에 붙는 단위
 * @param decimals 소수 자릿수
 * @param scale 표시할 때 곱하는 배율
 * @param description 설명 줄
 * @param color 이름 색
 * @param valueColor 수치 색
 */
public record LoreSpec(Boolean show, String name, String line, String lockedLine, String unit,
                       Integer decimals, Double scale, List<String> description,
                       String color, String valueColor) {
    /** 모든 값을 상위 설정에 맡기는 설정입니다. */
    public static final LoreSpec EMPTY = new LoreSpec(null, null, null, null, null, null, null, null, null, null);

    /**
     * 비어 있는 값을 상위 설정으로 채웁니다.
     *
     * @param base 상위 설정
     * @return 합쳐진 설정
     */
    public LoreSpec over(LoreSpec base) {
        return new LoreSpec(pick(show, base.show), pick(name, base.name), pick(line, base.line),
                pick(lockedLine, base.lockedLine), pick(unit, base.unit), pick(decimals, base.decimals),
                pick(scale, base.scale), pick(description, base.description), pick(color, base.color),
                pick(valueColor, base.valueColor));
    }

    private static <T> T pick(T value, T fallback) { return value != null ? value : fallback; }

    /** @return 표시하면 {@code true}. 기본값 {@code true} */
    public boolean shown() { return show == null || show; }
    /** @return 단위. 기본값 빈 문자열 */
    public String unitOrEmpty() { return unit == null ? "" : unit; }
    /** @return 소수 자릿수. 기본값 2 */
    public int decimalsOrDefault() { return decimals == null ? 2 : Math.max(0, decimals); }
    /** @return 배율. 기본값 1 */
    public double scaleOrOne() { return scale == null ? 1.0 : scale; }
    /** @return 설명 줄. 기본값 빈 목록 */
    public List<String> descriptionOrEmpty() { return description == null ? List.of() : description; }
}
