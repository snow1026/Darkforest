package io.github.lumpq.darkforest.enchant.event;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 인챈트 고정 상태가 바뀐 뒤 발생합니다.
 */
@SuppressWarnings("unused")
public final class EnchantLockedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Enchantment enchantment;
    private final int level;
    private final boolean locked;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param enchantment 대상 인챈트
     * @param level 현재 단계 또는 인챈트 레벨
     * @param locked 고정 여부
     */
    public EnchantLockedEvent(Player player, ItemStack item, Enchantment enchantment, int level, boolean locked) {
        super(player);
        this.item = item.clone();
        this.enchantment = enchantment;
        this.level = level;
        this.locked = locked;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 대상 인챈트 */
    public Enchantment getEnchantment() { return enchantment; }
    /** @return 현재 단계 또는 인챈트 레벨 */
    public int getLevel() { return level; }
    /** @return 고정됐으면 {@code true}, 해제됐으면 {@code false} */
    public boolean isLocked() { return locked; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
