package io.github.lumpq.darkforest.enchant.api.event;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired before an enchantment roll and before its cost is charged. */
@SuppressWarnings("unused")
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
    public int getCapacity() { return capacity; }
    public int getRolls() { return rolls; }
    public Component getCancelMessage() { return cancelMessage; }
    public void setCancelMessage(Component cancelMessage) { this.cancelMessage = cancelMessage; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
