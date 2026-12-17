package io.github.lumpq.darkforest.force.api.event;

import io.github.lumpq.darkforest.force.ForceConfig;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * 강화를 시도하기 직전(비용 차감 전)에 호출됩니다.
 * 취소하면 강화가 진행되지 않고, setChance 로 이번 시도의 확률을 바꿀 수 있습니다.
 * getItem() 은 복사본이므로 수정해도 실제 아이템에는 영향이 없습니다.
 */
public final class ForceEnhanceEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final ItemStack item;
    private final ForceConfig.Rule rule;
    private final int level;
    private final int target;
    private ForceConfig.Chance chance;
    private boolean cancelled;
    private Component cancelMessage;

    public ForceEnhanceEvent(@NotNull Player player, @NotNull ItemStack item, @NotNull ForceConfig.Rule rule,
                             int level, int target, @NotNull ForceConfig.Chance chance) {
        super(player);
        this.item = item.clone();
        this.rule = rule;
        this.level = level;
        this.target = target;
        this.chance = chance;
    }

    /** 강화 대상 아이템의 복사본 */
    public @NotNull ItemStack getItem() { return item.clone(); }

    /** 아이템이 속한 그룹 (items.yml) */
    public @NotNull ForceConfig.Rule getRule() { return rule; }

    /** 현재 강화 단계 */
    public int getLevel() { return level; }

    /** 시도하는 목표 단계 */
    public int getTarget() { return target; }

    public @NotNull ForceConfig.Chance getChance() { return chance; }

    /** 이번 시도에만 적용되는 확률로 교체 */
    public void setChance(@NotNull ForceConfig.Chance chance) { this.chance = chance; }

    /** 취소했을 때 플레이어에게 보낼 메시지 (null 이면 보내지 않음) */
    public Component getCancelMessage() { return cancelMessage; }

    public void setCancelMessage(Component cancelMessage) { this.cancelMessage = cancelMessage; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override public @NotNull HandlerList getHandlers() { return HANDLERS; }
    public static @NotNull HandlerList getHandlerList() { return HANDLERS; }
}
