package io.github.lumpq.darkforest.pylon;

import org.bukkit.Location;

import java.util.UUID;

/**
 * 설치된 파일런의 조회 시점 정보입니다.
 *
 * @param id 파일런 ID
 * @param family 소유한 가문의 이름
 * @param location 신호기 블록의 위치. 월드가 없으면 {@code null}
 * @param active 신호기가 켜져 보호 구역이 동작하는지
 */
public record Pylon(UUID id, String family, Location location, boolean active) {}
