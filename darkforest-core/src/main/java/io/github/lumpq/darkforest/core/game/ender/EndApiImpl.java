package io.github.lumpq.darkforest.core.game.ender;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.end.EndApi;
import io.github.lumpq.darkforest.end.EndState;

import java.time.Instant;
import java.util.Optional;

/** {@link EndApi} 구현입니다. 엔드 모듈이 시작되지 않았으면 제한이 없는 상태로 동작합니다. */
public final class EndApiImpl implements EndApi {
    private final DarkforestImpl darkforest;

    public EndApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override public EndState state() { return darkforest.endAccess() == null ? EndState.OPEN : darkforest.endAccess().state(); }

    @Override
    public Optional<Instant> nextOpening() {
        return darkforest.endAccess() == null ? Optional.empty() : darkforest.endAccess().nextOpening();
    }

    @Override public void open() { if (darkforest.endAccess() != null) darkforest.endAccess().open(); }
    @Override public void clearDragonClose() { if (darkforest.endAccess() != null) darkforest.endAccess().clearDragonClose(); }
}
