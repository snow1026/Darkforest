package io.github.lumpq.darkforest.pylon;

import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 가문이 설치한 파일런과 보호 구역을 조회하고 파일런 메뉴를 확장하는 서비스입니다. */
@SuppressWarnings("unused")
public interface PylonApi {
    /**
     * 지금 파일런 규칙이 적용되는지 확인합니다. 기본 설정에서는 팀 게임 중에만 적용됩니다.
     *
     * @return 적용되면 {@code true}
     */
    boolean isEnabled();

    /**
     * 설치된 모든 파일런을 반환합니다.
     *
     * @return 파일런 목록
     */
    Collection<Pylon> all();

    /**
     * 가문의 파일런을 반환합니다.
     *
     * @param family 가문 이름
     * @return 파일런 목록
     */
    Collection<Pylon> of(String family);

    /**
     * 블록이 파일런인지 확인합니다.
     *
     * @param block 확인할 블록
     * @return 파일런. 아니면 빈 값
     */
    Optional<Pylon> at(Block block);

    /**
     * 위치를 포함하는 활성화된 보호 구역의 가문을 반환합니다.
     *
     * @param location 확인할 위치
     * @return 소문자로 바꾼 가문 이름. 보호 구역이 아니면 빈 집합
     */
    Set<String> zonesAt(Location location);

    /**
     * 파일런 아이템을 만듭니다.
     *
     * @param amount 개수
     * @return 새 아이템. 파일런 모듈이 시작되지 않았으면 {@code null}
     */
    ItemStack createItem(int amount);

    /**
     * 메뉴의 기능이 켜져 있는지 확인합니다.
     *
     * @param feature 확인할 기능
     * @return 켜져 있으면 {@code true}
     */
    boolean isFeatureEnabled(PylonFeature feature);

    /**
     * 플레이어에게 파일런 메뉴를 엽니다. 파일런이 활성화되어 있고 플레이어가 그 가문에 속해 있어야 합니다.
     *
     * @param player 메뉴를 볼 플레이어
     * @param pylon 메뉴를 열 파일런
     * @return 메뉴를 열었으면 {@code true}
     */
    boolean openMenu(Player player, Pylon pylon);

    /**
     * 메뉴의 첫 화면에 버튼을 추가합니다. 소유자와 ID가 같은 버튼이 있으면 바꿉니다.
     *
     * @param button 추가할 버튼
     */
    void registerButton(PylonButton button);

    /**
     * 추가한 버튼을 제거합니다.
     *
     * @param button 제거할 버튼
     * @return 등록되어 있었으면 {@code true}
     */
    boolean unregisterButton(PylonButton button);

    /**
     * 창고에 들어 있는 아이템의 사본을 반환합니다. 바꿔도 창고에는 반영되지 않습니다.
     *
     * @param pylon 창고를 확인할 파일런
     * @return 비어 있지 않은 아이템 목록
     */
    List<ItemStack> storage(Pylon pylon);

    /**
     * 선물보관함에 있는 아이템 개수를 확인합니다.
     *
     * @param family 가문 이름
     * @param item {@code items.yml}의 아이템 ID
     * @return 개수
     */
    int gifts(String family, String item);

    /**
     * 선물보관함에 아이템을 넣습니다. 보관함 기능이 꺼져 있으면 넣지 않습니다.
     *
     * @param family 가문 이름
     * @param item {@code pylon.gift-box.items}에 있는 아이템 ID
     * @param amount 넣을 개수. 1 이상
     * @return 넣었으면 {@code true}
     */
    boolean addGift(String family, String item, int amount);

    /**
     * 가문의 파일런 기록을 최근 순서로 반환합니다.
     *
     * @param family 가문 이름
     * @return 기록. 없으면 빈 목록
     */
    List<PylonRecord> log(String family);

    /**
     * 가문이 적에게 잃고 아직 다시 얻지 않은 파일런 개수를 반환합니다.
     *
     * @param family 가문 이름
     * @return 개수
     */
    int lost(String family);

    /**
     * 파일런에 적용된 강화 항목과 단계를 반환합니다. 가문 단위로 강화하는 설정이면 가문의 모든 파일런이 같은 값을 가집니다.
     *
     * @param pylon 확인할 파일런
     * @return 항목 ID와 단계. 해금하지 않은 항목은 들어 있지 않음
     */
    Map<String, Integer> upgrades(Pylon pylon);
}
