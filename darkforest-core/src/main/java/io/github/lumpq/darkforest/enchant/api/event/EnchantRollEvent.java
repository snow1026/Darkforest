package io.github.lumpq.darkforest.enchant.api.event;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 인챈트를 굴리기 직전(비용 차감 전)에 호출됩니다. 취소하면 굴리지 않습니다.
 * getItem() 은 복사본이므로 수정해도 실제 아이템에는 영향이 없습니다.
 */
public final class EnchantRollEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final int capacity;
    private final int rolls;
    private boolean cancelled;
    private Component cancelMessage;

    public EnchantRollEvent(@NotNull Player player, @NotNull ItemStack item, int capacity, int rolls) {
        super(player);
        this.item = item.clone();
        this.capacity = capacity;
        this.rolls = rolls;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }

    /** 현재 인챈트 슬롯 수 */
    public int getCapacity() { return capacity; }

    /** 이 아이템을 지금까지 굴린 횟수 */
    public int getRolls() { return rolls; }

    /** 취소했을 때 플레이어에게 보낼 메시지 (null 이면 보내지 않음) */
    public Component getCancelMessage() { return cancelMessage; }

    public void setCancelMessage(Component cancelMessage) { this.cancelMessage = cancelMessage; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
