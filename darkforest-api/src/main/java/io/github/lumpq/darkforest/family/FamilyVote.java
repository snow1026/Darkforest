package io.github.lumpq.darkforest.family;

import java.time.Instant;
import java.util.List;

/**
 * 진행 중인 가문 투표의 특정 시점 사본입니다. 누가 무엇에 투표했는지는 공개하지 않습니다.
 *
 * @param id 투표 ID
 * @param family 가문 이름
 * @param type 종류: {@code leader}, {@code kick}, {@code redeem}, {@code question}
 * @param question 질문
 * @param starter 시작한 사람의 userName
 * @param options 선택지
 * @param endsAt 끝나는 시각
 * @param approval 투표가 끝나고 리더의 승인을 기다리는 중이면 {@code true}
 */
public record FamilyVote(String id, String family, String type, String question, String starter, List<String> options, Instant endsAt, boolean approval) {
    public FamilyVote {
        options = List.copyOf(options);
    }
}
