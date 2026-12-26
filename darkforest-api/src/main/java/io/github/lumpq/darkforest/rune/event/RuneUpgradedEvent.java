package io.github.lumpq.darkforest.rune.event;

import io.github.lumpq.darkforest.rune.Rune;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 룬 강화의 결과를 반영한 뒤 발생합니다. */
@SuppressWarnings("unused")
public final class RuneUpgradedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Rune rune;
    private final Rune next;
    private final boolean success;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param rune 강화하기 전의 룬
     * @param next 성공했을 때의 룬
     * @param success 성공했으면 {@code true}
     */
    public RuneUpgradedEvent(Player player, Rune rune, Rune next, boolean success) {
        super(player);
        this.rune = rune;
        this.next = next;
        this.success = success;
    }

    /** @return 강화하기 전의 룬 */
    public Rune getRune() { return rune; }
    /** @return 성공했을 때의 룬 */
    public Rune getNext() { return next; }
    /** @return 성공했으면 {@code true} */
    public boolean isSuccess() { return success; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
