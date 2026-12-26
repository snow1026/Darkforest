package io.github.lumpq.darkforest.family;

import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Optional;

/**
 * 가문을 조회하는 서비스입니다. 인증을 켜면 등록된 사용자, 끄면 마인크래프트 이름으로 구성원을 구분합니다.
 * 모든 메서드는 어느 스레드에서나 호출할 수 있습니다.
 */
@SuppressWarnings("unused")
public interface FamilyApi {
    /**
     * 가문 시스템이 켜져 있는지 확인합니다.
     *
     * @return 켜져 있으면 {@code true}
     */
    boolean isEnabled();

    /**
     * 모든 가문을 이름순으로 반환합니다.
     *
     * @return 가문 목록
     */
    Collection<Family> all();

    /**
     * 이름으로 가문을 찾습니다. 대소문자는 구분하지 않습니다.
     *
     * @param name 가문 이름
     * @return 가문. 없으면 빈 값
     */
    Optional<Family> find(String name);

    /**
     * 플레이어가 속한 가문을 찾습니다.
     *
     * @param player 확인할 플레이어
     * @return 가문. 등록되지 않았거나 가문이 없으면 빈 값
     */
    Optional<Family> of(OfflinePlayer player);

    /**
     * 두 플레이어가 같은 가문인지 확인합니다.
     *
     * @param first 첫 번째 플레이어
     * @param second 두 번째 플레이어
     * @return 둘 다 같은 가문에 속해 있으면 {@code true}
     */
    default boolean sameFamily(OfflinePlayer first, OfflinePlayer second) {
        return of(first).flatMap(family -> of(second).map(other -> other.name().equals(family.name()))).orElse(false);
    }

    /**
     * 플레이어가 가문의 리더인지 확인합니다.
     *
     * @param player 확인할 플레이어
     * @return 리더면 {@code true}
     */
    boolean isLeader(OfflinePlayer player);

    /**
     * 접속 중인 가문 구성원을 반환합니다.
     *
     * @param family 가문 이름
     * @return 리더를 포함한 플레이어 목록. 가문이 없으면 빈 목록
     */
    Collection<Player> online(String family);

    /**
     * 가문에서 진행 중인 투표를 반환합니다.
     *
     * @param family 가문 이름
     * @return 투표 목록. 없으면 빈 목록
     */
    Collection<FamilyVote> votes(String family);
}
