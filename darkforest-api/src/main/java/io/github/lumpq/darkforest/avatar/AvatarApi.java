package io.github.lumpq.darkforest.avatar;

import org.bukkit.entity.Entity;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/** 접속 종료 아바타를 조회하는 서비스입니다. 아바타의 인벤토리는 아이템 복사를 막기 위해 공개하지 않습니다. */
@SuppressWarnings("unused")
public interface AvatarApi {
    /**
     * 아바타 기능을 사용할 수 있는지 확인합니다.
     *
     * @return 켜져 있으면 {@code true}
     */
    boolean isEnabled();

    /**
     * 저장된 모든 아바타를 반환합니다.
     *
     * @return 아바타 목록
     */
    Collection<Avatar> all();

    /**
     * 플레이어의 아바타를 찾습니다.
     *
     * @param owner 주인의 UUID
     * @return 아바타. 접속 중이거나 아바타가 없으면 빈 값
     */
    Optional<Avatar> find(UUID owner);

    /**
     * 엔티티가 아바타의 본체 또는 히트박스인지 확인합니다. 전투나 보호 플러그인에서 아바타를 구분할 때 사용합니다.
     *
     * @param entity 확인할 엔티티
     * @return 주인의 UUID. 아바타가 아니면 빈 값
     */
    Optional<UUID> ownerOf(Entity entity);
}
