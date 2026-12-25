package io.github.lumpq.darkforest.pylon;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * 파일런 메뉴의 첫 화면에 추가하는 버튼입니다. {@link PylonApi#registerButton(PylonButton)}으로 등록하며,
 * 소유한 플러그인이 비활성화되면 자동으로 사라집니다. 모든 메서드는 메뉴를 보는 플레이어의 스레드에서 호출됩니다.
 */
public interface PylonButton {
    /**
     * 버튼을 소유한 플러그인을 반환합니다.
     *
     * @return 플러그인
     */
    Plugin owner();

    /**
     * 플러그인 안에서 고유한 ID를 반환합니다.
     *
     * @return 버튼 ID
     */
    String id();

    /**
     * 버튼 위치를 반환합니다. 메뉴 크기를 벗어나면 표시하지 않으며, 같은 자리의 기본 버튼을 대신합니다.
     *
     * @return 0부터 시작하는 슬롯 번호
     */
    int slot();

    /**
     * 표시할 아이템을 만듭니다. 메뉴가 열려 있는 동안 1초마다 다시 호출됩니다.
     *
     * @param viewer 메뉴를 보는 플레이어
     * @param pylon 메뉴를 연 파일런
     * @return 표시할 아이템
     */
    ItemStack icon(Player viewer, Pylon pylon);

    /**
     * 버튼을 보여 줄지 정합니다. 메뉴를 열 때 한 번 확인합니다.
     *
     * @param viewer 메뉴를 보는 플레이어
     * @param pylon 메뉴를 연 파일런
     * @return 보여 주려면 {@code true}
     */
    default boolean visible(Player viewer, Pylon pylon) { return true; }

    /**
     * 버튼을 눌렀을 때 호출됩니다. 클릭 이벤트가 끝난 다음 틱에 실행되므로 다른 창을 바로 열 수 있습니다.
     *
     * @param player 누른 플레이어
     * @param pylon 메뉴를 연 파일런
     */
    void click(Player player, Pylon pylon);
}
