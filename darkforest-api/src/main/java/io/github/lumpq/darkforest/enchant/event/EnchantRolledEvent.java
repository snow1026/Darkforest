package io.github.lumpq.darkforest.enchant.event;

import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 굴린 인챈트가 아이템에 적용된 뒤 발생합니다.
 */
@SuppressWarnings("unused")
public final class EnchantRolledEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final EnchantRollResult result;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param result 결과
     */
    public EnchantRolledEvent(Player player, ItemStack item, EnchantRollResult result) {
        super(player);
        this.item = item.clone();
        this.result = result;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 결과 */
    public EnchantRollResult getResult() { return result; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
