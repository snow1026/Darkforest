package io.github.lumpq.darkforest.enhance.event;

import io.github.lumpq.darkforest.enhance.EnhanceResult;
import io.github.lumpq.darkforest.enhance.EnhanceRule;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NonNull;

/**
 * 강화 결과가 아이템에 적용된 뒤 발생합니다.
 */
@SuppressWarnings("unused")
public final class EnhancedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final EnhanceRule rule;
    private final int fromLevel;
    private final int toLevel;
    private final EnhanceResult result;
    private final boolean protectedUsed;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param item 대상 아이템
     * @param rule 강화 그룹
     * @param fromLevel 이전 단계
     * @param toLevel 이후 단계
     * @param result 결과
     * @param protectedUsed 보호 아이템 사용 여부
     */
    public EnhancedEvent(Player player, ItemStack item, EnhanceRule rule,
                         int fromLevel, int toLevel, EnhanceResult result, boolean protectedUsed) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.result = result;
        this.protectedUsed = protectedUsed;
    }

    /** @return 대상 아이템의 사본 */
    public ItemStack getItem() { return item.clone(); }
    /** @return 강화 그룹 */
    public EnhanceRule getRule() { return rule; }
    /** @return 강화 전 단계 */
    public int getFromLevel() { return fromLevel; }
    /** @return 강화 후 단계. 파괴됐으면 강화 전 단계 */
    public int getToLevel() { return toLevel; }
    /** @return 결과 */
    public EnhanceResult getResult() { return result; }
    /** @return 보호 아이템이 파괴나 하락을 막았으면 {@code true} */
    public boolean isProtectedUsed() { return protectedUsed; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
