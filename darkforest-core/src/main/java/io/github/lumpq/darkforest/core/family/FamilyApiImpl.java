package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.family.Family;
import io.github.lumpq.darkforest.family.FamilyApi;
import org.bukkit.OfflinePlayer;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** {@link FamilyApi} 구현입니다. 인증 모듈이 시작되지 않았으면 가문이 없는 것으로 동작합니다. */
public final class FamilyApiImpl implements FamilyApi {
    private final DarkforestImpl darkforest;

    public FamilyApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override
    public boolean isEnabled() {
        return darkforest.familyService() != null && darkforest.familyService().enabled();
    }

    @Override
    public Collection<Family> all() {
        if (!isEnabled()) return List.of();
        return darkforest.familyService().store().all().stream().map(FamilyApiImpl::view)
                .sorted(Comparator.comparing(Family::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @Override
    public Optional<Family> find(String name) {
        return isEnabled() ? Optional.ofNullable(darkforest.familyService().store().byName(name)).map(FamilyApiImpl::view)
                : Optional.empty();
    }

    @Override
    public Optional<Family> of(OfflinePlayer player) {
        if (!isEnabled()) return Optional.empty();
        AuthUser user = darkforest.auth().store().byUuid(player.getUniqueId());
        return user == null ? Optional.empty()
                : Optional.ofNullable(darkforest.familyService().store().containing(user.userName())).map(FamilyApiImpl::view);
    }

    static Family view(FamilyData data) {
        return new Family(data.familyName(), data.leader(), data.members(), data.prefix(), data.description(), data.maxMembers());
    }
}
