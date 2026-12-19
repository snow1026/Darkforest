package io.github.lumpq.darkforest.enchant.api.event;

import net.kyori.adventure.text.Component;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired before an enchantment lock or unlock action. */
@SuppressWarnings("unused")
public final class EnchantLockEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Enchantment enchantment;
    private final int level;
    private final boolean unlock;
    private boolean cancelled;
    private Component cancelMessage;

    public EnchantLockEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull Enchantment enchantment, int level, boolean unlock) {
        super(player);
        this.item = item.clone();
        this.enchantment = enchantment;
        this.level = level;
        this.unlock = unlock;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull Enchantment getEnchantment() { return enchantment; }
    public int getLevel() { return level; }
    public boolean isUnlock() { return unlock; }
    public Component getCancelMessage() { return cancelMessage; }
    public void setCancelMessage(Component cancelMessage) { this.cancelMessage = cancelMessage; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
