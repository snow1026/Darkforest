package io.github.lumpq.darkforest.pylon.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jspecify.annotations.NonNull;

import java.util.List;

/** 가문이 구성원을 추방하고 잃은 파일런을 다시 얻기 직전에 발생합니다. 취소하면 아무도 추방되지 않습니다. */
@SuppressWarnings("unused")
public final class PylonRedeemEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final String family;
    private final List<String> expelled;
    private boolean cancelled;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param player 재획득을 확정한 플레이어
     * @param family 가문 이름
     * @param expelled 추방할 구성원의 이름
     */
    public PylonRedeemEvent(Player player, String family, List<String> expelled) {
        super(player);
        this.family = family;
        this.expelled = List.copyOf(expelled);
    }

    /**
     * 파일런을 다시 얻는 가문을 반환합니다.
     *
     * @return 가문 이름
     */
    public String getFamily() { return family; }

    /**
     * 무작위로 정해진 추방 대상을 반환합니다.
     *
     * @return 구성원 이름. 수정할 수 없음
     */
    public List<String> getExpelled() { return expelled; }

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
