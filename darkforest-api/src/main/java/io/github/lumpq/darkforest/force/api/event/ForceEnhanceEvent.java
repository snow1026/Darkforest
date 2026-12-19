package io.github.lumpq.darkforest.force.api.event;

import io.github.lumpq.darkforest.force.api.ForceChance;
import io.github.lumpq.darkforest.force.api.ForceRule;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** Fired before an enhancement attempt and before its cost is charged. */
@SuppressWarnings("unused")
public final class ForceEnhanceEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final ForceRule rule;
    private final int level;
    private final int target;
    private ForceChance chance;
    private boolean cancelled;
    private Component cancelMessage;

    public ForceEnhanceEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull ForceRule rule,
                             int level, int target, @NotNull ForceChance chance) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.level = level;
        this.target = target;
        this.chance = chance;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull ForceRule getRule() { return rule; }
    public int getLevel() { return level; }
    public int getTarget() { return target; }
    public @NotNull ForceChance getChance() { return chance; }
    public void setChance(@NotNull ForceChance chance) { this.chance = chance; }
    public Component getCancelMessage() { return cancelMessage; }
    public void setCancelMessage(Component cancelMessage) { this.cancelMessage = cancelMessage; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
