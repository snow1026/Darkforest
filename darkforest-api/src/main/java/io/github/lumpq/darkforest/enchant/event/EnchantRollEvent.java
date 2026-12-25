package io.github.lumpq.darkforest.enchant.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 비용을 받기 전, 랜덤 인챈트를 굴릴 때 발생합니다.
 */
@SuppressWarnings("unused")
public final class EnchantRollEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final int capacity;
    private final int rolls;
    private boolean cancelled;
    private String cancelMessage;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param capacity 슬롯 수
     * @param rolls 굴린 횟수
     */
    public EnchantRollEvent(Player player, ItemStack item, int capacity, int rolls) {
        super(player);
        this.item = item.clone();
        this.capacity = capacity;
        this.rolls = rolls;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 현재 슬롯 수 */
    public int getCapacity() { return capacity; }
    /** @return 지금까지 굴린 횟수 */
    public int getRolls() { return rolls; }
    /** @return 취소했을 때 플레이어에게 보낼 MiniMessage. 없으면 {@code null} */
    public String getCancelMessage() { return cancelMessage; }
    /**
     * 취소 안내를 정합니다.
     *
     * @param cancelMessage MiniMessage 문자열. 보내지 않으려면 {@code null}
     */
    public void setCancelMessage(String cancelMessage) { this.cancelMessage = cancelMessage; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
