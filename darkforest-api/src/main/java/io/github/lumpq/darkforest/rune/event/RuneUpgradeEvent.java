package io.github.lumpq.darkforest.rune.event;

import io.github.lumpq.darkforest.rune.Rune;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/** 비용을 받기 전, 룬을 강화하려고 할 때 발생합니다. 취소하거나 확률을 바꿀 수 있습니다. */
@SuppressWarnings("unused")
public final class RuneUpgradeEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Rune rune;
    private final Rune next;
    private double chance;
    private boolean cancelled;
    private String cancelMessage;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 룬 아이템 또는 룬을 새긴 장비
     * @param rune 지금 룬
     * @param next 성공했을 때의 룬
     * @param chance 성공 확률(%)
     */
    public RuneUpgradeEvent(Player player, ItemStack item, Rune rune, Rune next, double chance) {
        super(player);
        this.item = item.clone();
        this.rune = rune;
        this.next = next;
        this.chance = chance;
    }

    /** @return 룬 아이템 또는 룬을 새긴 장비의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 지금 룬 */
    public Rune getRune() { return rune; }
    /** @return 성공했을 때의 룬 */
    public Rune getNext() { return next; }
    /** @return 성공 확률(%) */
    public double getChance() { return chance; }
    /**
     * 이번 시도의 확률을 바꿉니다.
     *
     * @param chance 성공 확률(%)
     */
    public void setChance(double chance) { this.chance = chance; }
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
