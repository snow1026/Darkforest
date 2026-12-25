package io.github.lumpq.darkforest.core.avatar;

import io.github.lumpq.darkforest.avatar.Avatar;
import io.github.lumpq.darkforest.avatar.AvatarApi;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.entity.Entity;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** {@link AvatarApi} 구현입니다. 아바타 모듈이 시작되지 않았으면 아바타가 없는 것으로 동작합니다. */
public final class AvatarApiImpl implements AvatarApi {
    private final DarkforestImpl darkforest;

    public AvatarApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override
    public boolean isEnabled() {
        return darkforest.avatarManager() != null && darkforest.avatarManager().settings().enabled();
    }

    @Override
    public Collection<Avatar> all() {
        return darkforest.avatarManager() == null ? List.of() : darkforest.avatarManager().views();
    }

    @Override
    public Optional<Avatar> find(UUID owner) {
        return darkforest.avatarManager() == null ? Optional.empty() : Optional.ofNullable(darkforest.avatarManager().view(owner));
    }

    @Override
    public Optional<UUID> ownerOf(Entity entity) {
        return darkforest.avatarManager() == null ? Optional.empty() : Optional.ofNullable(darkforest.avatarManager().ownerOf(entity));
    }
}
