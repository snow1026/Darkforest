package io.github.lumpq.darkforest.avatar;

import org.bukkit.Location;

import java.util.UUID;

/**
 * 접속을 종료한 플레이어 대신 월드에 남아 있는 아바타의 특정 시점 사본입니다.
 *
 * @param owner 주인의 UUID
 * @param name 표시되는 이름
 * @param location 마지막 위치. 월드가 로드되어 있지 않으면 {@link Location#getWorld()}가 {@code null}
 * @param health 남은 체력
 * @param maxHealth 최대 체력
 * @param dead 이미 죽은 아바타면 {@code true}. 주인이 접속할 때 처리됨
 */
public record Avatar(UUID owner, String name, Location location, double health, double maxHealth, boolean dead) {}
