package io.github.lumpq.darkforest.material;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** {@code items.yml}의 {@code materials}에 있는 강화 재료 획득과 장비 분해를 다루는 서비스입니다. */
@SuppressWarnings("unused")
public interface MaterialApi {
    /**
     * 방법이 지금 켜져 있는지 확인합니다. 팀 게임 중에만 쓰는 설정도 함께 봅니다.
     *
     * @param source 확인할 방법
     * @return 재료를 얻을 수 있으면 {@code true}
     */
    boolean isEnabled(MaterialSource source);

    /**
     * 아이템 하나를 분해하면 나오는 재료를 반환합니다.
     *
     * @param item 장비 또는 룬 아이템. {@code null} 허용
     * @return 재료. 강화한 장비처럼 분해할 수 없으면 {@code null}
     */
    MaterialYield dismantle(ItemStack item);

    /**
     * 플레이어가 이번 1시간 안에 사냥으로 더 얻을 수 있는 개수를 반환합니다.
     *
     * @param player 확인할 플레이어
     * @param itemId {@code items.yml}의 아이템 ID
     * @return 개수. 한도가 없으면 {@link Integer#MAX_VALUE}, 사냥으로 얻을 수 없는 아이템이면 0
     */
    int huntingLeft(Player player, String itemId);

    /**
     * 플레이어에게 장비 분해 창을 엽니다.
     *
     * @param player 창을 볼 플레이어
     * @return 열었으면 {@code true}. 분해가 꺼져 있으면 {@code false}
     */
    boolean openDismantle(Player player);
}
