package io.github.lumpq.darkforest.enchant;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.cost.CostEntry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 랜덤 인챈트 서비스입니다. 조작 메서드는 비용을 받지 않고 전달한 아이템을 직접 수정합니다.
 *
 * <p>관련 이벤트는 {@code io.github.lumpq.darkforest.enchant.event} 패키지에 있습니다.
 */
@SuppressWarnings("unused")
public interface EnchantApi {
    /**
     * 실행 중인 인챈트 서비스를 반환합니다.
     *
     * @return 인챈트 API
     * @throws IllegalStateException Darkforest가 활성화되지 않은 경우
     */
    static EnchantApi get() {
        return Darkforest.get().enchant();
    }

    /** @return 랜덤 인챈트가 켜져 있으면 {@code true}. 꺼져 있으면 바닐라 인챈트 테이블이 동작함 */
    boolean isActive();

    /** @return 랜덤 인챈트를 적용할 수 있는 아이템이면 {@code true} */
    boolean isEnchantable(ItemStack item);

    /** @return 현재 인챈트 슬롯 수. 한 번도 굴리지 않았으면 초기값 */
    int capacity(ItemStack item);

    /** @return 설정된 최대 슬롯 수 */
    int maxCapacity();

    /**
     * 슬롯 수를 직접 설정합니다.
     *
     * @param item 수정할 아이템
     * @param capacity 1부터 최대 슬롯 수까지의 값
     */
    void setCapacity(ItemStack item, int capacity);

    /** @return 이 아이템을 굴린 횟수 */
    int rolls(ItemStack item);

    /**
     * 다음 굴림에 필요한 비용을 반환합니다.
     *
     * @param item 확인할 아이템
     * @return 비용 목록. 무료면 빈 목록
     */
    List<CostEntry> costs(ItemStack item);

    /** @return 다음 굴림에서 슬롯이 늘어날 확률(%) */
    double growthChance(ItemStack item);

    /** @return 고정된 인챈트 목록 */
    List<LockedEnchantment> locks(ItemStack item);

    /** @return 인챈트가 고정되어 있으면 {@code true} */
    boolean isLocked(ItemStack item, Enchantment enchantment);

    /**
     * 인챈트를 굴립니다.
     *
     * @param item 수정할 아이템
     * @return 굴린 결과
     */
    EnchantRollResult roll(ItemStack item);

    /**
     * 붙어 있는 인챈트를 고정합니다.
     *
     * @param item 수정할 아이템
     * @param enchantment 고정할 인챈트
     * @param permanent 영구 고정 여부
     * @return 고정했으면 {@code true}. 붙어 있지 않으면 {@code false}
     */
    boolean lock(ItemStack item, Enchantment enchantment, boolean permanent);

    /**
     * 인챈트 고정을 해제합니다.
     *
     * @return 해제했으면 {@code true}
     */
    boolean unlock(ItemStack item, Enchantment enchantment);

    /**
     * 플레이어에게 랜덤 인챈트 창을 엽니다. 월드나 권한 제한에 걸리면 안내 메시지를 보냅니다.
     *
     * @param player 창을 볼 플레이어
     */
    void open(Player player);

    /** 랜덤 인챈트 정보(인챈트, 슬롯, 고정, lore)를 모두 지웁니다. */
    void clear(ItemStack item);

    /** 현재 설정으로 lore를 다시 만듭니다. */
    void refreshLore(ItemStack item);
}
