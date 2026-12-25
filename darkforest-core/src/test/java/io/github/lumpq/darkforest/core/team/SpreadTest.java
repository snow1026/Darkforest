package io.github.lumpq.darkforest.core.team;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SpreadTest {
    @Test
    void familiesStayInsideTheAreaAndFarApart() {
        Random random = new Random(7);
        List<double[]> points = new ArrayList<>();
        for (int i = 0; i < 8; i++) points.add(Spread.farthest(points, 100, -50, 1000, random));
        for (int i = 0; i < points.size(); i++) {
            assertTrue(Math.abs(points.get(i)[0] - 100) <= 1000 && Math.abs(points.get(i)[1] + 50) <= 1000);
            for (int j = 0; j < i; j++) {
                assertTrue(Math.hypot(points.get(i)[0] - points.get(j)[0], points.get(i)[1] - points.get(j)[1]) > 400);
            }
        }
    }

    @Test
    void formatsDurations() {
        assertEquals("1일", GameService.format(86_400_000L));
        assertEquals("23시간 59분", GameService.format(86_399_000L - 1));
        assertEquals("1분 30초", GameService.format(90_000L));
        assertEquals("0초", GameService.format(0));
    }
}
