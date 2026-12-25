package io.github.lumpq.darkforest.avatar.event;

import io.github.lumpq.darkforest.avatar.Avatar;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jspecify.annotations.NonNull;

/** 아바타가 죽고 아이템 처리가 끝난 뒤에 발생합니다. */
@SuppressWarnings("unused")
public final class AvatarDeathEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Avatar avatar;
    private final Player killer;

    /**
     * 이벤트를 만듭니다. Darkforest 내부 전용입니다.
     *
     * @param avatar 죽은 아바타
     * @param killer 죽인 플레이어. 없으면 {@code null}
     */
    public AvatarDeathEvent(Avatar avatar, Player killer) {
        this.avatar = avatar;
        this.killer = killer;
    }

    /** @return 죽은 아바타 */
    public Avatar getAvatar() { return avatar; }
    /** @return 죽인 플레이어. 플레이어가 아니면 {@code null} */
    public Player getKiller() { return killer; }
    @Override public @NonNull HandlerList getHandlers() { return HANDLERS; }
    /** @return Bukkit이 사용하는 handler 목록 */
    public static HandlerList getHandlerList() { return HANDLERS; }
}
