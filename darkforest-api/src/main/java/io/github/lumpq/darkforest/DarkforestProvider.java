package io.github.lumpq.darkforest;

import java.util.Optional;

/** 실행 중인 {@link Darkforest} 구현을 보관합니다. {@link #set(Darkforest)}는 Darkforest 플러그인만 호출합니다. */
public final class DarkforestProvider {
    private static volatile Darkforest darkforest;

    private DarkforestProvider() {}

    /**
     * 활성화된 서비스를 반환합니다.
     *
     * @return 활성화된 서비스
     * @throws IllegalStateException Darkforest가 활성화되지 않은 경우
     */
    public static Darkforest get() {
        Darkforest current = darkforest;
        if (current == null) {
            throw new IllegalStateException("Darkforest가 활성화되지 않았습니다. plugin.yml의 depend를 확인하세요.");
        }
        return current;
    }

    /**
     * 활성화된 서비스를 예외 없이 조회합니다.
     *
     * @return 활성화된 서비스 또는 빈 값
     */
    public static Optional<Darkforest> find() {
        return Optional.ofNullable(darkforest);
    }

    /**
     * 서비스 구현을 교체합니다. 플러그인 내부 전용입니다.
     *
     * @param value 새 구현. 비활성화할 때는 {@code null}
     */
    public static void set(Darkforest value) {
        darkforest = value;
    }
}
