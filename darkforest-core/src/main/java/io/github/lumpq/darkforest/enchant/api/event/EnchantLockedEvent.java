package io.github.lumpq.darkforest.enchant.api.event;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/** 인챈트 고정(또는 해제)이 끝난 직후에 호출됩니다. */
public final class EnchantLockedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final Enchantment enchantment;
    private final int level;
    private final boolean locked;

    public EnchantLockedEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull Enchantment enchantment, int level, boolean locked) {
        super(player);
        this.item = item.clone();
        this.enchantment = enchantment;
        this.level = level;
        this.locked = locked;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull Enchantment getEnchantment() { return enchantment; }
    public int getLevel() { return level; }

    /** true 면 고정됨, false 면 고정이 해제됨 */
    public boolean isLocked() { return locked; }

    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
