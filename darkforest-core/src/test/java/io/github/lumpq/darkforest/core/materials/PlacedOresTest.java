package io.github.lumpq.darkforest.core.materials;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PlacedOresTest {
    @Test
    void everyPositionInChunkIsDistinct() {
        Set<Integer> seen = new HashSet<>();
        for (int y = -64; y < 320; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) assertTrue(seen.add(PlacedOres.pack(x, y, z)));
        assertEquals(PlacedOres.pack(3, -59, 5), PlacedOres.pack(-13, -59, -11), "음수 좌표도 청크 안의 위치로 계산");
    }

    @Test
    void addsOnceAndRemoves() {
        int[] one = PlacedOres.with(new int[0], 7);
        assertSame(one, PlacedOres.with(one, 7));
        assertArrayEquals(new int[]{9}, PlacedOres.without(PlacedOres.with(one, 9), 7));
    }
}
