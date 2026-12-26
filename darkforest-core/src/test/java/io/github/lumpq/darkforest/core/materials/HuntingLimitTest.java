package io.github.lumpq.darkforest.core.materials;

import io.github.lumpq.darkforest.core.materials.MaterialService.Hunted;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HuntingLimitTest {
    @Test
    void stopsAtTheLimitAndStartsAgainAfterAnHour() {
        assertEquals(3, Hunted.left(null, 3, 5, 0));
        Hunted own = new Hunted(0, 0).plus(3, 1000);
        assertEquals(2, Hunted.left(own, 3, 5, 2000));
        own = own.plus(2, 2000);
        assertEquals(0, Hunted.left(own, 3, 5, 3_600_000));
        assertEquals(3, Hunted.left(own, 3, 5, 3_700_000));
        assertEquals(1, own.plus(1, 3_700_000).amount());
        assertEquals(7, Hunted.left(own, 7, 0, 2000), "0이면 제한 없음");
    }
}
