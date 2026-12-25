package io.github.lumpq.darkforest.pylon.event;

import io.github.lumpq.darkforest.pylon.Pylon;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 파일런 강화 항목을 해금하거나 단계를 올리기 직전에 발생합니다. 취소하면 비용을 받지 않습니다. */
@SuppressWarnings("unused")
public final class PylonUpgradeEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Pylon pylon;
    private final String upgrade;
    private final int level;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 강화하는 플레이어
     * @param pylon 메뉴를 연 파일런
     * @param upgrade 강화 항목의 ID
     * @param level 도달할 단계
     */
    public PylonUpgradeEvent(Player player, Pylon pylon, String upgrade, int level) {
        super(player);
        this.pylon = pylon;
        this.upgrade = upgrade;
        this.level = level;
    }

    /**
     * 메뉴를 연 파일런을 반환합니다.
     *
     * @return 파일런
     */
    public Pylon getPylon() { return pylon; }

    /**
     * 강화 항목의 ID를 반환합니다. 일반 방식이면 단계의 이름입니다.
     *
     * @return {@code pylon.yml}에 적은 ID
     */
    public String getUpgrade() { return upgrade; }

    /**
     * 도달할 단계를 반환합니다.
     *
     * @return 1부터 시작하는 항목의 단계
     */
    public int getLevel() { return level; }

    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean cancel) { cancelled = cancel; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
