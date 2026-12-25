package io.github.lumpq.darkforest.core.team;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** game/state.json: 서버를 껐다 켜도 이어지는 팀 게임 상태 */
final class GameState {
    /** @param until 다시 접속할 수 있는 시각(밀리초). 0이면 제한 없음 */
    static final class Death {
        String name = "";
        long until;
        /** 이번 제한의 전체 길이(밀리초). 부활 비용의 기준 */
        long total;
        boolean leader;
        int deaths;
        /** 아바타가 죽어 다음 접속 때 사망 처리가 한 번 더 일어나는지 */
        boolean pendingAvatarDeath;
        /** 가문에 파일런이 없을 때 죽어서, 파일런이 다시 설치될 때까지 접속할 수 없는지 */
        boolean waitPylon;
        /** 접속 제한이 풀린 뒤 처음 접속하면 부활 위치로 옮길지 */
        boolean returning;
    }

    boolean running;
    String startedAt = "";
    /** 이번 게임에서 가문 위치로 옮긴 플레이어 */
    Set<String> placed = new HashSet<>();
    /** 시작 파일런을 받은 가문 */
    Set<String> supplied = new HashSet<>();
    Map<String, Death> deaths = new HashMap<>();
    /** 이번 게임에서 파일런을 한 번이라도 설치한 가문(소문자) */
    Set<String> settled = new HashSet<>();

    /** 가문 이름(소문자) → 구성원이 접속한 채 파일런 없이 보낸 시간(밀리초) */
    Map<String, Long> bare = new HashMap<>();

    /** 멈춘 시각(밀리초). 0이면 진행 중. 다시 시작하면 멈춰 있던 시간만큼 모든 시각을 뒤로 미룸 */
    long pausedAt;
    String pauseReason = "";

    /** 시작한 시각(밀리초) */
    long startedMillis;
    /** 가문 이름(소문자) → 이번 게임의 기록. 합병되거나 사라진 가문도 남음 */
    Map<String, GameResult.Team> teams = new HashMap<>();
    /** 승패가 정해져 종료를 기다리는 중 */
    boolean finished;
    /** 자동으로 끝낼 시각. 0이면 끝내지 않음 */
    long stopAt;
    /** 이미 보낸 남은 시간 안내 */
    Set<String> warned = new HashSet<>();

    GameResult.Team team(String family) {
        return teams.computeIfAbsent(Victory.key(family), key -> {
            GameResult.Team team = new GameResult.Team();
            team.name = family;
            return team;
        });
    }

    GameState normalized() {
        if (placed == null) placed = new HashSet<>();
        if (supplied == null) supplied = new HashSet<>();
        if (deaths == null) deaths = new HashMap<>();
        if (settled == null) settled = new HashSet<>();
        if (bare == null) bare = new HashMap<>();
        if (pauseReason == null) pauseReason = "";
        if (teams == null) teams = new HashMap<>();
        if (warned == null) warned = new HashSet<>();
        return this;
    }
}
