package io.github.lumpq.darkforest.rune.event;

import io.github.lumpq.darkforest.rune.Rune;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/** 룬을 쓰기 전, 장비에 새기려고 할 때 발생합니다. 취소할 수 있습니다. */
@SuppressWarnings("unused")
public final class RuneEngraveEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Rune rune;
    private final Rune previous;
    private boolean cancelled;
    private String cancelMessage;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 장비
     * @param rune 새길 룬
     * @param previous 이미 새겨져 있어 사라질 룬. 없으면 {@code null}
     */
    public RuneEngraveEvent(Player player, ItemStack item, Rune rune, Rune previous) {
        super(player);
        this.item = item.clone();
        this.rune = rune;
        this.previous = previous;
    }

    /** @return 대상 장비의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 새길 룬 */
    public Rune getRune() { return rune; }
    /** @return 이미 새겨져 있어 사라질 룬. 없으면 {@code null} */
    public Rune getPrevious() { return previous; }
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
