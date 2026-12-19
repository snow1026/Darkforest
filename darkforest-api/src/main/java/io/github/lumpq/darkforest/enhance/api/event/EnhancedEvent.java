package io.github.lumpq.darkforest.enhance.api.event;

import io.github.lumpq.darkforest.enhance.api.EnhanceResult;
import io.github.lumpq.darkforest.enhance.api.EnhanceRule;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired after an enhancement result has been applied. */
@SuppressWarnings("unused")
public final class EnhancedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final EnhanceRule rule;
    private final int fromLevel;
    private final int toLevel;
    private final EnhanceResult result;
    private final boolean protectedUsed;

    public EnhancedEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull EnhanceRule rule,
                         int fromLevel, int toLevel, @NotNull EnhanceResult result, boolean protectedUsed) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.result = result;
        this.protectedUsed = protectedUsed;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull EnhanceRule getRule() { return rule; }
    public int getFromLevel() { return fromLevel; }
    public int getToLevel() { return toLevel; }
    public @NotNull EnhanceResult getResult() { return result; }
    public boolean isProtectedUsed() { return protectedUsed; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
