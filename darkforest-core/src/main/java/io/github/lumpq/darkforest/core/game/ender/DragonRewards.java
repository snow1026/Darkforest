package io.github.lumpq.darkforest.core.game.ender;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** 드래곤 보상의 총 가치를 아이템 개수로 바꿉니다. */
final class DragonRewards {
    /**
     * @param price 한 개의 가치
     * @param weight 뽑힐 비중
     */
    record Entry(String id, double price, double weight) {}

    private DragonRewards() {}

    /** 남은 가치로 살 수 있는 아이템을 비중에 따라 하나씩 고름 */
    static Map<String, Integer> pick(double value, List<Entry> entries, int maxItems, RandomGenerator random) {
        Map<String, Integer> amounts = new LinkedHashMap<>();
        for (int count = 0; count < maxItems; count++) {
            double left = value;
            List<Entry> affordable = entries.stream().filter(entry -> entry.price() > 0 && entry.weight() > 0 && entry.price() <= left).toList();
            if (affordable.isEmpty()) break;
            double roll = random.nextDouble() * affordable.stream().mapToDouble(Entry::weight).sum();
            Entry chosen = affordable.getLast();
            for (Entry entry : affordable) {
                roll -= entry.weight();
                if (roll < 0) {
                    chosen = entry;
                    break;
                }
            }
            amounts.merge(chosen.id(), 1, Integer::sum);
            value -= chosen.price();
        }
        return amounts;
    }

    /** 개수를 최대 piles 묶음으로 고르게 나눔 */
    static int[] split(int amount, int piles) {
        int[] parts = new int[Math.min(amount, Math.max(1, piles))];
        for (int i = 0; i < parts.length; i++) parts[i] = amount / parts.length + (i < amount % parts.length ? 1 : 0);
        return parts;
    }
}
