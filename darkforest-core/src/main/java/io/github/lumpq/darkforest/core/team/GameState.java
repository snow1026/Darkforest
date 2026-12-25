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
    }

    boolean running;
    String startedAt = "";
    /** 이번 게임에서 가문 위치로 옮긴 플레이어 */
    Set<String> placed = new HashSet<>();
    /** 시작 파일런을 받은 가문 */
    Set<String> supplied = new HashSet<>();
    Map<String, Death> deaths = new HashMap<>();

    GameState normalized() {
        if (placed == null) placed = new HashSet<>();
        if (supplied == null) supplied = new HashSet<>();
        if (deaths == null) deaths = new HashMap<>();
        return this;
    }
}
