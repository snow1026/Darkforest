package io.github.lumpq.darkforest.core.family;

import java.util.UUID;

/**
 * 가문 소속을 판단할 때 쓰는 사용자입니다.
 *
 * @param name 가문 파일에 저장되는 이름. 인증을 켜면 등록 이름(userName), 끄면 마인크래프트 이름
 */
public record Identity(UUID uniqueId, String name, String minecraftName) {}
