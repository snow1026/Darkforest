package io.github.lumpq.darkforest.enchant.event;

import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired after an enchantment roll has been applied. */
@SuppressWarnings("unused")
public final class EnchantRolledEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final EnchantRollResult result;

    public EnchantRolledEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull EnchantRollResult result) {
        super(player);
        this.item = item.clone();
        this.result = result;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull EnchantRollResult getResult() { return result; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
