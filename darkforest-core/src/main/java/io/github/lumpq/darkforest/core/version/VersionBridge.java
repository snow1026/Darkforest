package io.github.lumpq.darkforest.core.version;

import io.github.lumpq.darkforest.core.version.nametag.NameTagBridge;

/**
 * 서버 내부 클래스를 써야 하는 구현 묶음입니다.
 *
 * @param id 선택된 버전 모듈. 맞는 모듈이 없으면 {@code baseline}
 * @param nameTags 머리 위 이름표 패킷 처리. 사용할 수 없으면 {@code null}
 */
public record VersionBridge(String id, NameTagBridge nameTags) {
    /** 이름표 패킷 처리만 빠지고 나머지 기능은 모두 동작 */
    public static VersionBridge baseline() {
        return new VersionBridge("baseline", null);
    }
}
