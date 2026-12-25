package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.cost.CostRegistry;
import io.github.lumpq.darkforest.enchant.EnchantApi;
import io.github.lumpq.darkforest.enhance.EnhanceApi;

import java.util.Optional;

/**
 * Darkforest의 공개 서비스 진입점입니다.
 *
 * <p>서버에서 Darkforest 플러그인이 활성화된 뒤 {@link #get()}으로 접근합니다. 애드온의 {@code plugin.yml}에는
 * {@code depend: [Darkforest]}를 적어야 합니다. 애드온이 등록한 항목은 애드온이 비활성화될 때 자동으로 해제됩니다.
 */
@SuppressWarnings("unused")
public interface Darkforest {
    /**
     * 현재 서버에서 실행 중인 Darkforest 서비스를 반환합니다.
     *
     * @return 활성화된 서비스
     * @throws IllegalStateException Darkforest가 아직 활성화되지 않았거나 이미 비활성화된 경우
     */
    static Darkforest get() {
        return DarkforestProvider.get();
    }

    /**
     * Darkforest를 선택 의존성(softdepend)으로 쓰는 플러그인을 위한 조회입니다.
     *
     * @return 활성화된 서비스. 활성화되지 않았으면 빈 값
     */
    static Optional<Darkforest> find() {
        return DarkforestProvider.find();
    }

    /**
     * 장비 강화 서비스를 반환합니다.
     *
     * @return 강화 API
     */
    EnhanceApi enhance();

    /**
     * 랜덤 인챈트 서비스를 반환합니다.
     *
     * @return 인챈트 API
     */
    EnchantApi enchant();

    /**
     * 강화와 랜덤 인챈트가 함께 쓰는 비용 종류 registry를 반환합니다.
     *
     * @return 비용 registry
     */
    CostRegistry costs();
}
