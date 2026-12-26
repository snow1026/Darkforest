package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.game.GameApi;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** {@link GameApi} 구현입니다. 모듈이 시작되지 않았으면 게임이 없는 것으로 동작합니다. */
public final class GameApiImpl implements GameApi {
    private final DarkforestImpl darkforest;

    public GameApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    @Override public boolean isRunning() { return darkforest.gameService() != null && darkforest.gameService().running(); }

    @Override
    public Optional<Location> spawn(String family) {
        FamilyData data = darkforest.familyService() == null ? null : darkforest.familyService().store().byName(family);
        return data == null || data.spawn() == null ? Optional.empty() : Optional.ofNullable(data.spawn().location());
    }

    @Override
    public Duration deathBan(OfflinePlayer player) {
        return darkforest.gameService() == null ? Duration.ZERO : Duration.ofMillis(darkforest.gameService().remaining(player.getUniqueId()));
    }

    @Override
    public boolean revive(OfflinePlayer player) {
        return darkforest.gameService() != null && darkforest.gameService().revive(player.getUniqueId());
    }

    @Override
    public CompletableFuture<Boolean> start() {
        return darkforest.gameService() == null ? CompletableFuture.completedFuture(false) : darkforest.gameService().start().thenApply(FamilyService.Result::ok);
    }

    @Override public boolean isPaused() { return darkforest.gameService() != null && darkforest.gameService().paused(); }
    @Override public boolean pause(String reason) { return darkforest.gameService() != null && darkforest.gameService().pause(reason).ok(); }
    @Override public boolean resume() { return darkforest.gameService() != null && darkforest.gameService().resume().ok(); }
    @Override public boolean stop() { return darkforest.gameService() != null && darkforest.gameService().stop().ok(); }
    @Override public int deaths(OfflinePlayer player) { return darkforest.gameService() == null ? 0 : darkforest.gameService().deaths(player.getUniqueId()); }

    @Override
    public Optional<String> lastWinner() {
        GameResult last = darkforest.gameService() == null ? null : darkforest.gameService().victory().last();
        return last == null || last.winner().isEmpty() ? Optional.empty() : Optional.of(last.winner());
    }
}
