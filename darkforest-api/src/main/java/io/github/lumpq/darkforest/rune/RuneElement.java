package io.github.lumpq.darkforest.rune;

import java.util.List;
import java.util.Set;

/**
 * {@code runes.yml}에 정의된 룬의 속성입니다.
 *
 * @param id 속성 ID
 * @param name 표시 이름(MiniMessage)
 * @param kinds 새길 수 있는 장비의 종류. 기본 설정은 {@code weapon}, {@code bow}, {@code armor}
 * @param groups 새길 수 있는 강화 그룹 이름
 * @param grades 쓸 수 있는 등급. 낮은 것부터
 */
public record RuneElement(String id, String name, List<String> kinds, Set<String> groups, List<RuneGrade> grades) {
    public RuneElement {
        kinds = List.copyOf(kinds);
        groups = Set.copyOf(groups);
        grades = List.copyOf(grades);
    }
}
