package io.github.lumpq.darkforest.item;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Collection;

/**
 * {@code items.yml}의 {@code custom}에 정의된 아이템을 만들고 식별하는 서비스입니다.
 *
 * <pre>{@code
 * ItemStack stones = Darkforest.get().items().create("enhance-stone", 16);
 * boolean dust = "enchant-dust".equals(Darkforest.get().items().idOf(item));
 * }</pre>
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface ItemApi {
    /** 장비를 강화할 때 쓰는 기본 아이템의 ID입니다. */
    String ENHANCE_STONE = "enhance-stone";
    /** 랜덤 인챈트를 굴릴 때 쓰는 기본 아이템의 ID입니다. */
    String ENCHANT_DUST = "enchant-dust";
    /** 강화 실패로 인한 파괴와 하락을 막는 기본 아이템의 ID입니다. */
    String PROTECT_STONE = "protect-stone";
    /** 룬을 강화할 때 쓰는 기본 아이템의 ID입니다. */
    String MAGIC_SHARD = "magic-shard";
    /** 높은 등급의 룬을 강화할 때 쓰는 기본 아이템의 ID입니다. */
    String MAGIC_PIECE = "magic-piece";

    /**
     * 정의된 아이템 ID를 반환합니다.
     *
     * @return 수정할 수 없는 ID 목록
     */
    Collection<String> ids();

    /**
     * 아이템을 만듭니다.
     *
     * @param id 아이템 ID
     * @param amount 개수. 1보다 작으면 1
     * @return 새 아이템. 정의되지 않은 ID면 {@code null}
     */
    ItemStack create(String id, int amount);

    /**
     * 아이템이 어떤 커스텀 아이템인지 확인합니다. 설정의 {@code match} 규칙을 따릅니다.
     *
     * @param item 확인할 아이템. {@code null} 허용
     * @return 아이템 ID. 커스텀 아이템이 아니면 {@code null}
     */
    String idOf(ItemStack item);

    /**
     * 아이템을 지급합니다. 인벤토리에 들어가지 않는 아이템은 플레이어 위치에 떨어뜨립니다.
     * 파일런 선물보관함에 모으도록 설정한 아이템은 가문의 보관함으로 들어갑니다. {@link io.github.lumpq.darkforest.item.event.ItemGiveEvent}가 먼저 발생합니다.
     *
     * @param player 받을 플레이어
     * @param id 아이템 ID
     * @param amount 개수
     * @return 지급했으면 {@code true}. 정의되지 않은 ID거나 이벤트가 취소되면 {@code false}
     */
    boolean give(Player player, String id, int amount);

    /**
     * 플레이어가 가진 커스텀 아이템 개수를 셉니다. 갑옷과 보조 손은 제외합니다.
     *
     * @param player 확인할 플레이어
     * @param id 아이템 ID
     * @return 개수. 정의되지 않은 ID면 0
     */
    int count(Player player, String id);

    /**
     * 플레이어의 인벤토리에서 커스텀 아이템을 가져갑니다. 모자라면 아무것도 가져가지 않습니다.
     *
     * @param player 대상 플레이어
     * @param id 아이템 ID
     * @param amount 개수. 1 이상
     * @return 모두 가져갔으면 {@code true}
     */
    boolean take(Player player, String id, int amount);
}
