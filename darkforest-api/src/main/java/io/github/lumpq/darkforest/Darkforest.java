package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.avatar.AvatarApi;
import io.github.lumpq.darkforest.cost.CostRegistry;
import io.github.lumpq.darkforest.enchant.EnchantApi;
import io.github.lumpq.darkforest.end.EndApi;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.family.FamilyApi;
import io.github.lumpq.darkforest.game.GameApi;
import io.github.lumpq.darkforest.item.ItemApi;
import io.github.lumpq.darkforest.material.MaterialApi;
import io.github.lumpq.darkforest.pylon.PylonApi;
import io.github.lumpq.darkforest.rune.RuneApi;

import java.util.Optional;

/**
 * Darkforest의 공개 서비스 진입점입니다. Paper, Spigot, Folia에서 같은 API를 사용합니다.
 *
 * <pre>{@code
 * // plugin.yml: depend: [Darkforest]
 * int level = Darkforest.get().enhance().level(player.getInventory().getItemInMainHand());
 * Darkforest.get().items().give(player, "enhance-stone", 3);
 * }</pre>
 *
 * <p>애드온이 등록한 능력치, 특수 능력, 룬 효과, 비용 종류, lore 요소는 애드온이 비활성화될 때 자동으로 해제됩니다.
 *
 * <p><b>텍스트.</b> 이 API의 모든 표시 문자열은 MiniMessage 형식입니다. 플레이어 이름처럼 외부에서 들어온 값은
 * SnowLib의 {@code SnowText.escape(...)}로 감싸세요.
 *
 * <p><b>스레드.</b> 별도 설명이 없으면 메인 스레드에서 호출합니다. Folia에서는 전달하는 플레이어나 엔티티를 소유한
 * region의 스레드에서 호출해야 합니다.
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

    /**
     * 강화석, 마법가루처럼 {@code items.yml}에 정의된 아이템 서비스를 반환합니다.
     *
     * @return 커스텀 아이템 API
     */
    ItemApi items();

    /**
     * 가문 조회 서비스를 반환합니다.
     *
     * @return 가문 API
     */
    FamilyApi families();

    /**
     * 접속 종료 아바타 조회 서비스를 반환합니다.
     *
     * @return 아바타 API
     */
    AvatarApi avatars();

    /**
     * 엔드 개방 일정 서비스를 반환합니다.
     *
     * @return 엔드 API
     */
    EndApi end();

    /**
     * 팀 게임 서비스를 반환합니다.
     *
     * @return 게임 API
     */
    GameApi game();

    /**
     * 파일런과 보호 구역 서비스를 반환합니다.
     *
     * @return 파일런 API
     */
    PylonApi pylons();

    /**
     * 룬 서비스를 반환합니다.
     *
     * @return 룬 API
     */
    RuneApi runes();

    /**
     * 강화 재료 획득과 장비 분해 서비스를 반환합니다.
     *
     * @return 재료 API
     */
    MaterialApi materials();
}
