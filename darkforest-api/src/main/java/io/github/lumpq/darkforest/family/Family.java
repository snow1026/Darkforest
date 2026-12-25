package io.github.lumpq.darkforest.family;

import java.util.List;

/**
 * 가문 정보의 특정 시점 사본입니다. 이름은 모두 인증 시스템의 {@code userName}입니다.
 *
 * @param name 가문 이름
 * @param leader 리더. 없으면 {@code null}
 * @param members 리더를 제외한 멤버. 수정할 수 없음
 * @param prefix 이름 앞에 붙는 MiniMessage 문자열. 없으면 빈 문자열
 * @param description 가문 소개. 없으면 빈 문자열
 * @param maxMembers 최대 인원. 0이면 서버 기본 설정을 따름
 */
public record Family(String name, String leader, List<String> members, String prefix, String description, int maxMembers) {
    public Family {
        members = List.copyOf(members);
    }

    /**
     * 리더 또는 멤버인지 확인합니다. 대소문자는 구분하지 않습니다.
     *
     * @param userName 확인할 userName
     * @return 가문에 속해 있으면 {@code true}
     */
    public boolean contains(String userName) {
        return userName != null && (userName.equalsIgnoreCase(leader)
                || members.stream().anyMatch(userName::equalsIgnoreCase));
    }

    /**
     * 리더를 포함한 인원을 반환합니다.
     *
     * @return 전체 인원
     */
    public int size() {
        return members.size() + (leader == null ? 0 : 1);
    }
}
