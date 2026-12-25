package io.github.lumpq.darkforest.cost;

import java.util.Collection;

/**
 * 비용 종류 registry입니다. 강화와 랜덤 인챈트가 같은 registry를 사용하므로 한 번 등록한 종류를 양쪽 설정에서 쓸 수 있습니다.
 *
 * <p>사용 여부는 {@code registry.yml}의 {@code registry.costs.<id>}에서 설정합니다.
 */
@SuppressWarnings("unused")
public interface CostRegistry {
    /**
     * {@code costs.yml}의 {@code type}으로 쓸 수 있는 비용 종류를 등록합니다.
     *
     * @param type 등록할 비용 종류
     * @throws IllegalArgumentException 같은 ID가 이미 등록된 경우
     */
    void register(CostType type);

    /**
     * 비용 종류를 해제합니다.
     *
     * @param id 비용 종류 ID
     * @return 등록되어 있던 종류를 해제했으면 {@code true}
     */
    boolean unregister(String id);

    /**
     * 비용 종류를 조회합니다.
     *
     * @param id 비용 종류 ID
     * @return 비용 종류. 없으면 {@code null}
     */
    CostType get(String id);

    /**
     * 등록된 모든 비용 종류를 등록 순서대로 반환합니다.
     *
     * @return 수정할 수 없는 목록
     */
    Collection<CostType> all();

    /**
     * 서버 설정에서 이 비용 종류가 켜져 있는지 확인합니다.
     *
     * @param type 비용 종류
     * @return 켜져 있으면 {@code true}
     */
    boolean isEnabled(CostType type);
}
