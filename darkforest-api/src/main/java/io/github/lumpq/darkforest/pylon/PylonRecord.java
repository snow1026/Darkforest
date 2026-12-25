package io.github.lumpq.darkforest.pylon;

import java.time.Instant;

/**
 * 가문의 파일런 기록 한 줄입니다.
 *
 * @param time 일어난 시각
 * @param type 종류. {@code pylon.yml}의 {@code pylon.log.types}에 있는 이름
 * @param player 관련된 플레이어. 없으면 빈 문자열
 * @param family 상대 가문. 없으면 빈 문자열
 * @param location 파일런의 좌표. 없으면 빈 문자열
 */
public record PylonRecord(Instant time, String type, String player, String family, String location) {}
