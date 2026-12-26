package io.github.lumpq.darkforest.material;

/**
 * 아이템을 분해했을 때 나오는 재료입니다.
 *
 * @param itemId {@code items.yml}의 아이템 ID
 * @param amount 개수
 */
public record MaterialYield(String itemId, int amount) {}
