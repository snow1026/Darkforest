package io.github.lumpq.darkforest.pylon.event;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

/** 모든 설치 조건을 통과한 파일런을 설치하기 직전에 발생합니다. 취소하면 설치되지 않습니다. */
@SuppressWarnings("unused")
public final class PylonPlaceEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Block block;
    private final String family;
    private String cancelMessage;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 플레이어
     * @param block 설치할 블록
     * @param family 소유할 가문
     */
    public PylonPlaceEvent(Player player, Block block, String family) {
        super(player);
        this.block = block;
        this.family = family;
    }

    /**
     * 설치할 블록을 반환합니다.
     *
     * @return 신호기 블록
     */
    public Block getBlock() { return block; }

    /**
     * 파일런을 소유할 가문을 반환합니다.
     *
     * @return 가문 이름
     */
    public String getFamily() { return family; }

    /**
     * 취소했을 때 보낼 안내를 반환합니다.
     *
     * @return MiniMessage 문자열. 없으면 {@code null}
     */
    public String getCancelMessage() { return cancelMessage; }

    /**
     * 취소했을 때 보낼 안내를 정합니다.
     *
     * @param message MiniMessage 문자열. 보내지 않으려면 {@code null}
     */
    public void setCancelMessage(String message) { cancelMessage = message; }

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
