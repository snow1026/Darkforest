package io.github.lumpq.darkforest.core.game.ender;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class DragonRewardsTest {
    private static final List<DragonRewards.Entry> ITEMS = List.of(new DragonRewards.Entry("dust", 10_000, 1), new DragonRewards.Entry("stone", 10_000, 1));

    @Test
    void spendsTheWholeValue() {
        Map<String, Integer> amounts = DragonRewards.pick(1_000_000, ITEMS, 640, new Random(1));
        assertEquals(100, amounts.values().stream().mapToInt(Integer::intValue).sum());
        assertTrue(amounts.get("dust") > 25 && amounts.get("stone") > 25);
        assertTrue(DragonRewards.pick(9_999, ITEMS, 640, new Random(1)).isEmpty());
    }

    @Test
    void respectsLimitWeightAndInvalidPrices() {
        assertEquals(Map.of("a", 5), DragonRewards.pick(1e9, List.of(new DragonRewards.Entry("a", 1, 1), new DragonRewards.Entry("b", 1, 0), new DragonRewards.Entry("c", 0, 9)), 5, new Random(1)));
        assertTrue(DragonRewards.pick(100, List.of(), 5, new Random(1)).isEmpty());
    }

    @Test
    void splitsEvenly() {
        assertArrayEquals(new int[]{4, 3, 3}, DragonRewards.split(10, 3));
        assertArrayEquals(new int[]{1, 1}, DragonRewards.split(2, 14));
        assertEquals(0, Arrays.stream(DragonRewards.split(0, 14)).sum());
    }
}
