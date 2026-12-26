package io.github.lumpq.darkforest.game;

import org.bukkit.Location;
import org.bukkit.OfflinePlayer;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** {@code /darkforest start}로 시작하는 팀 게임을 조회하고 진행하는 서비스입니다. */
@SuppressWarnings("unused")
public interface GameApi {
    /**
     * 팀 게임이 진행 중인지 확인합니다.
     *
     * @return 진행 중이면 {@code true}
     */
    boolean isRunning();

    /**
     * 팀 게임이 멈춰 있는지 확인합니다. 멈춘 동안에는 사망 제한과 제한 시간이 흐르지 않습니다.
     *
     * @return 진행 중인 게임이 멈춰 있으면 {@code true}
     */
    boolean isPaused();

    /**
     * 진행 중인 팀 게임을 멈춥니다. {@code /darkforest pause}와 같습니다.
     *
     * @param reason 플레이어에게 보여 줄 이유. {@code null}이면 기본 문구
     * @return 멈췄으면 {@code true}. 진행 중이 아니거나 이미 멈춰 있으면 {@code false}
     */
    boolean pause(String reason);

    /**
     * 멈춘 팀 게임을 다시 이어 갑니다. {@code /darkforest resume}과 같습니다.
     *
     * @return 이어 갔으면 {@code true}. 멈춘 게임이 없으면 {@code false}
     */
    boolean resume();

    /**
     * 가문이 산개된 위치를 반환합니다. 구성원은 이 위치에서 부활합니다.
     *
     * @param family 가문 이름
     * @return 시작 위치. 정해지지 않았거나 월드가 없으면 빈 값
     */
    Optional<Location> spawn(String family);

    /**
     * 사망으로 접속할 수 없는 남은 시간을 반환합니다. 가문의 파일런이 다시 설치되기를 기다리는 제한은 끝나는 시각이 없어 포함하지 않습니다.
     *
     * @param player 확인할 플레이어
     * @return 남은 시간. 제한이 없으면 {@link Duration#ZERO}
     */
    Duration deathBan(OfflinePlayer player);

    /**
     * 사망으로 인한 접속 제한을 비용 없이 바로 풉니다. 죽은 횟수는 유지됩니다.
     *
     * @param player 부활시킬 플레이어
     * @return 제한을 풀었으면 {@code true}. 제한 중이 아니면 {@code false}
     */
    boolean revive(OfflinePlayer player);

    /**
     * 팀 게임을 시작하고 가문을 산개합니다. {@code /darkforest start}와 같습니다.
     *
     * @return 산개 위치를 모두 찾은 뒤 완료되는 결과. 시작했으면 {@code true}, 이미 진행 중이거나 조건이 맞지 않으면 {@code false}
     */
    CompletableFuture<Boolean> start();

    /**
     * 진행 중인 팀 게임을 끝냅니다. {@code /darkforest stop}과 같습니다.
     *
     * @return 끝냈으면 {@code true}. 진행 중이 아니면 {@code false}
     */
    boolean stop();

    /**
     * 이번 게임에서 플레이어가 죽은 횟수를 반환합니다. 접속 제한이 적용된 죽음만 셉니다.
     *
     * @param player 확인할 플레이어
     * @return 죽은 횟수
     */
    int deaths(OfflinePlayer player);

    /**
     * 가장 최근에 승패가 정해진 게임의 승리 가문을 반환합니다.
     *
     * @return 가문 이름. 끝난 게임이 없거나 무승부였으면 빈 값
     */
    Optional<String> lastWinner();
}
