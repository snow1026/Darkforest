package io.github.lumpq.darkforest.item.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 명령어, 상점, 보상, API로 커스텀 아이템을 지급하기 직전에 발생합니다. 선물보관함으로 들어가는 지급도 포함합니다. */
@SuppressWarnings("unused")
public final class ItemGiveEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final String id;
    private int amount;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 플레이어
     * @param id 아이템 ID
     * @param amount 개수
     */
    public ItemGiveEvent(Player player, String id, int amount) {
        super(player);
        this.id = id;
        this.amount = amount;
    }

    /**
     * 지급할 아이템의 ID를 반환합니다.
     *
     * @return {@code items.yml}의 ID
     */
    public String getItemId() { return id; }

    /**
     * 지급할 개수를 반환합니다.
     *
     * @return 개수
     */
    public int getAmount() { return amount; }

    /**
     * 지급할 개수를 바꿉니다.
     *
     * @param amount 1보다 작으면 지급하지 않음
     */
    public void setAmount(int amount) { this.amount = amount; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
