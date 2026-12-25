package io.github.lumpq.darkforest.core.pylon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** pylon/state.json */
final class PylonState {
    List<PylonData> pylons = new ArrayList<>();
    /** 가문 이름(소문자) → 아이템 ID → 개수 */
    Map<String, Map<String, Integer>> gifts = new HashMap<>();
    /** 가문 이름(소문자) → 정찰을 다시 쓸 수 있는 시각 */
    Map<String, Long> scoutReadyAt = new HashMap<>();
    /** 정찰 중 겉날개로 바꿔 둔 흉갑. 플레이어 UUID → 아이템(Base64), 입고 있지 않았으면 빈 문자열 */
    Map<String, String> scoutChests = new HashMap<>();

    /** 가문 이름(소문자) → 오래된 순서의 기록 */
    Map<String, List<Entry>> logs = new HashMap<>();
    /** 가문 이름(소문자) → 끈 알림. "메시지 키:game" 또는 "메시지 키:discord" */
    Map<String, Set<String>> muted = new HashMap<>();

    /** 가문 이름(소문자) → 적에게 잃고 다시 얻지 않은 파일런 개수 */
    Map<String, Integer> lost = new HashMap<>();
    /** 가문 이름(소문자) → 받을 사람이 없어 아직 주지 못한 파일런 개수 */
    Map<String, Integer> owed = new HashMap<>();

    /** 기록 한 줄 */
    static final class Entry {
        long time;
        String type = "";
        String player = "";
        String family = "";
        String location = "";
    }

    PylonState normalized() {
        if (pylons == null) pylons = new ArrayList<>();
        pylons.removeIf(pylon -> pylon == null || pylon.id == null || pylon.family == null || pylon.world == null);
        if (gifts == null) gifts = new HashMap<>();
        if (scoutReadyAt == null) scoutReadyAt = new HashMap<>();
        if (scoutChests == null) scoutChests = new HashMap<>();
        if (logs == null) logs = new HashMap<>();
        if (muted == null) muted = new HashMap<>();
        if (lost == null) lost = new HashMap<>();
        if (owed == null) owed = new HashMap<>();
        return this;
    }
}
