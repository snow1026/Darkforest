package io.github.lumpq.darkforest.force.api.event;

import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceConfig;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 강화 결과가 처리된 직후에 호출됩니다. (읽기 전용 알림: 퀘스트, 기록, 보상 등에 사용)
 * 파괴된 경우에도 파괴되기 전 아이템의 복사본이 전달됩니다.
 */
public final class ForceEnhancedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final ForceConfig.Rule rule;
    private final int fromLevel;
    private final int toLevel;
    private final Force.Result result;
    private final boolean protectedUsed;

    public ForceEnhancedEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull ForceConfig.Rule rule,
                              int fromLevel, int toLevel, @NotNull Force.Result result, boolean protectedUsed) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.fromLevel = fromLevel;
        this.toLevel = toLevel;
        this.result = result;
        this.protectedUsed = protectedUsed;
    }

    public @NotNull ItemStack getItem() { return item.clone(); }
    public @NotNull ForceConfig.Rule getRule() { return rule; }
    public int getFromLevel() { return fromLevel; }
    /** 결과 단계 (파괴되면 시도 전 단계와 같음) */
    public int getToLevel() { return toLevel; }
    public @NotNull Force.Result getResult() { return result; }
    /** 보호 아이템이 사용되어 파괴/하락이 실패(유지)로 바뀐 경우 true */
    public boolean isProtectedUsed() { return protectedUsed; }

    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
