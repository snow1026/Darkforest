package io.github.lumpq.darkforest.enhance.event;

import io.github.lumpq.darkforest.enhance.EnhanceChance;
import io.github.lumpq.darkforest.enhance.EnhanceRule;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 비용을 받기 전, 강화를 시도할 때 발생합니다. 취소하거나 확률을 바꿀 수 있습니다.
 *
 * <pre>{@code
 * @EventHandler
 * public void onEnhance(EnhanceEvent event) {
 *     if (event.getTarget() > 7 && !event.getPlayer().hasPermission("vip")) {
 *         event.setCancelled(true);
 *         event.setCancelMessage("<red>8강부터는 VIP만 도전할 수 있습니다.");
 *     }
 * }
 * }</pre>
 */
@SuppressWarnings("unused")
public final class EnhanceEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final EnhanceRule rule;
    private final int level;
    private final int target;
    private EnhanceChance chance;
    private boolean cancelled;
    private String cancelMessage;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param rule 강화 그룹
     * @param level 현재 단계 또는 인챈트 레벨
     * @param target 목표 단계
     * @param chance 확률
     */
    public EnhanceEvent(Player player, ItemStack item, EnhanceRule rule,
                        int level, int target, EnhanceChance chance) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.level = level;
        this.target = target;
        this.chance = chance;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 강화 그룹 */
    public EnhanceRule getRule() { return rule; }
    /** @return 현재 단계 또는 인챈트 레벨 */
    public int getLevel() { return level; }
    /** @return 목표 단계 */
    public int getTarget() { return target; }
    /** @return 적용할 확률 */
    public EnhanceChance getChance() { return chance; }
    /**
     * 이번 시도의 확률을 바꿉니다. 합이 100을 넘으면 비율에 맞게 줄입니다.
     *
     * @param chance 새 확률
     */
    public void setChance(EnhanceChance chance) { this.chance = chance; }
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
