package io.github.lumpq.darkforest.rune.event;

import io.github.lumpq.darkforest.rune.Rune;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/** 장비에 룬을 새긴 뒤 발생합니다. */
@SuppressWarnings("unused")
public final class RuneEngravedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Rune rune;
    private final Rune previous;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 룬을 새긴 장비
     * @param rune 새긴 룬
     * @param previous 사라진 룬. 없으면 {@code null}
     */
    public RuneEngravedEvent(Player player, ItemStack item, Rune rune, Rune previous) {
        super(player);
        this.item = item.clone();
        this.rune = rune;
        this.previous = previous;
    }

    /** @return 룬을 새긴 장비의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 새긴 룬 */
    public Rune getRune() { return rune; }
    /** @return 사라진 룬. 없으면 {@code null} */
    public Rune getPrevious() { return previous; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
