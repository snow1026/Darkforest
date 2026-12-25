package io.github.lumpq.darkforest.enchant.event;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 비용을 받기 전, 인챈트를 고정하거나 고정을 해제할 때 발생합니다.
 */
@SuppressWarnings("unused")
public final class EnchantLockEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final ItemStack item;
    private final Enchantment enchantment;
    private final int level;
    private final boolean unlock;
    private boolean cancelled;
    private String cancelMessage;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param enchantment 대상 인챈트
     * @param level 현재 단계 또는 인챈트 레벨
     * @param unlock 고정 해제 여부
     */
    public EnchantLockEvent(Player player, ItemStack item, Enchantment enchantment, int level, boolean unlock) {
        super(player);
        this.item = item.clone();
        this.enchantment = enchantment;
        this.level = level;
        this.unlock = unlock;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 대상 인챈트 */
    public Enchantment getEnchantment() { return enchantment; }
    /** @return 현재 단계 또는 인챈트 레벨 */
    public int getLevel() { return level; }
    /** @return 고정 해제면 {@code true} */
    public boolean isUnlock() { return unlock; }
    /** @return 취소했을 때 플레이어에게 보낼 MiniMessage. 없으면 {@code null} */
    public String getCancelMessage() { return cancelMessage; }
    /**
     * 취소 안내를 정합니다.
     *
     * @param cancelMessage MiniMessage 문자열. 보내지 않으려면 {@code null}
     */
    public void setCancelMessage(String cancelMessage) { this.cancelMessage = cancelMessage; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
