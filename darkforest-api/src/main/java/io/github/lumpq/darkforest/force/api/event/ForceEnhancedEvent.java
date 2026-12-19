package io.github.lumpq.darkforest.force.api.event;

import io.github.lumpq.darkforest.force.api.ForceResult;
import io.github.lumpq.darkforest.force.api.ForceRule;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired after an enhancement result has been applied. */
@SuppressWarnings("unused")
public final class ForceEnhancedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final ForceRule rule;
    private final int fromLevel;
    private final int toLevel;
    private final ForceResult result;
    private final boolean protectedUsed;

    public ForceEnhancedEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull ForceRule rule,
                              int fromLevel, int toLevel, @NotNull ForceResult result, boolean protectedUsed) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.result = result;
        this.protectedUsed = protectedUsed;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull ForceRule getRule() { return rule; }
    public int getFromLevel() { return fromLevel; }
    public int getToLevel() { return toLevel; }
    public @NotNull ForceResult getResult() { return result; }
    public boolean isProtectedUsed() { return protectedUsed; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
