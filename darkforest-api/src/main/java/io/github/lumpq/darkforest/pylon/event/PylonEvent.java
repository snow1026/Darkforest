package io.github.lumpq.darkforest.pylon.event;

import io.github.lumpq.darkforest.pylon.Pylon;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 파일런이 설치, 활성화, 비활성화, 파괴된 뒤 발생합니다. 취소할 수 없습니다. */
@SuppressWarnings("unused")
public final class PylonEvent extends Event {
    /** 파일런에 일어난 일입니다. */
    public enum Type {
        /** 설치됨 */
        PLACED,
        /** 신호기가 켜져 보호 구역이 동작하기 시작함 */
        ACTIVATED,
        /** 신호기가 꺼져 보호 구역이 멈춤 */
        DEACTIVATED,
        /** 부서지거나 명령어로 제거됨 */
        DESTROYED
    }

    private static final HandlerList HANDLERS = new HandlerList();
    private final Pylon pylon;
    private final Type type;
    private final Player player;

    /**
     * 이벤트를 만듭니다. Darkforest가 사용합니다.
     *
     * @param pylon 파일런
     * @param type 일어난 일
     * @param player 설치하거나 부순 플레이어. 없으면 {@code null}
     */
    public PylonEvent(Pylon pylon, Type type, Player player) {
        this.pylon = pylon;
        this.type = type;
        this.player = player;
    }

    /**
     * 파일런을 반환합니다.
     *
     * @return 이벤트가 발생한 시점의 파일런
     */
    public Pylon getPylon() { return pylon; }

    /**
     * 일어난 일을 반환합니다.
     *
     * @return 종류
     */
    public Type getType() { return type; }

    /**
     * 설치하거나 부순 플레이어를 반환합니다.
     *
     * @return 플레이어. 플레이어가 한 일이 아니면 {@code null}
     */
    public Player getPlayer() { return player; }

    @Override public HandlerList getHandlers() { return HANDLERS; }

    /**
     * Bukkit이 사용하는 handler 목록을 반환합니다.
     *
     * @return handler 목록
     */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
