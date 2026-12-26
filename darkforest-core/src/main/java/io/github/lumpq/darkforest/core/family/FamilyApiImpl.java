package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.family.Family;
import io.github.lumpq.darkforest.family.FamilyVote;
import io.github.lumpq.darkforest.family.FamilyApi;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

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
        return Optional.ofNullable(darkforest.familyService().familyOf(player.getUniqueId())).map(FamilyApiImpl::view);
    }

    @Override public boolean isLeader(OfflinePlayer player) { return isEnabled() && darkforest.familyService().isLeader(player.getUniqueId()); }

    @Override
    public Collection<Player> online(String family) {
        FamilyData data = isEnabled() ? darkforest.familyService().store().byName(family) : null;
        return data == null ? List.of() : List.copyOf(darkforest.familyService().online(data));
    }

    @Override
    public Collection<FamilyVote> votes(String family) {
        return darkforest.votes() == null || !darkforest.votes().enabled() ? List.of() : darkforest.votes().of(family).stream().map(darkforest.votes()::view).toList();
    }

    static Family view(FamilyData data) {
        return new Family(data.familyName(), data.leader(), data.members(), data.prefix(), data.description(), data.maxMembers());
    }
}
