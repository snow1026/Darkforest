package io.github.lumpq.darkforest.material.event;

import io.github.lumpq.darkforest.material.MaterialSource;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 채굴, 낚시, 사냥, 분해로 강화 재료를 얻기 직전에 발생합니다. 취소하거나 개수를 바꿀 수 있습니다. */
@SuppressWarnings("unused")
public final class MaterialGainEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final MaterialSource source;
    private final String itemId;
    private int amount;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param source 얻은 방법
     * @param itemId {@code items.yml}의 아이템 ID
     * @param amount 개수
     */
    public MaterialGainEvent(Player player, MaterialSource source, String itemId, int amount) {
        super(player);
        this.source = source;
        this.itemId = itemId;
        this.amount = amount;
    }

    /** @return 얻은 방법 */
    public MaterialSource getSource() { return source; }
    /** @return {@code items.yml}의 아이템 ID */
    public String getItemId() { return itemId; }
    /** @return 개수 */
    public int getAmount() { return amount; }
    /**
     * 얻을 개수를 바꿉니다. 1보다 작으면 얻지 못합니다.
     *
     * @param amount 개수
     */
    public void setAmount(int amount) { this.amount = amount; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
