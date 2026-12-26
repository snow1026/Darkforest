package io.github.lumpq.darkforest.rune.event;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 룬이 고정 피해를 주기 직전에 발생합니다. 취소하거나 피해를 바꿀 수 있습니다. Folia에서는 대상을 소유한 스레드에서 발생합니다. */
@SuppressWarnings("unused")
public final class RuneDamageEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final LivingEntity target;
    private double damage;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param player 플레이어
     * @param target 맞을 엔티티
     * @param damage 피해. {@code combat.max-damage}로 제한된 값
     */
    public RuneDamageEvent(Player player, LivingEntity target, double damage) {
        super(player);
        this.target = target;
        this.damage = damage;
    }

    /** @return 맞을 엔티티 */
    public LivingEntity getTarget() { return target; }
    /** @return 피해. {@code combat.max-damage}로 제한된 값 */
    public double getDamage() { return damage; }
    /**
     * 줄 피해를 바꿉니다. 0 이하면 피해를 주지 않습니다.
     *
     * @param damage 피해. {@code combat.max-damage}로 제한된 값
     */
    public void setDamage(double damage) { this.damage = damage; }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
