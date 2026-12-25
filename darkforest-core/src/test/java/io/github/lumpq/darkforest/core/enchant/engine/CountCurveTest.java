package io.github.lumpq.darkforest.core.enchant.engine;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CountCurveTest {
    @Test
    void defaultFormulaHalvesEachSlot() {
        CountCurve c = new CountCurve(CountCurve.Mode.FORMULA, "100 / pow(2, x)", new TreeMap<>(), 0, 0, 0, 100);
        assertEquals(50.0, c.chance(1, Map.of()), 1e-9);
        assertEquals(25.0, c.chance(2, Map.of()), 1e-9);
        assertEquals(12.5, c.chance(3, Map.of()), 1e-9);
        assertEquals(6.25, c.chance(4, Map.of()), 1e-9);
    }

    @Test
    void tableCarriesForwardAndFallsBackToDefault() {
        TreeMap<Integer, Double> t = new TreeMap<>(Map.of(1, 50.0, 2, 25.0, 4, 6.25));
        CountCurve c = new CountCurve(CountCurve.Mode.TABLE, "", t, 0, 1.0, 0, 100);
        assertEquals(1.0, c.chance(0, Map.of()), 1e-9);
        assertEquals(25.0, c.chance(3, Map.of()), 1e-9);
        assertEquals(6.25, c.chance(5, Map.of()), 1e-9);
    }

    @Test
    void constantAndClamping() {
        assertEquals(20.0, new CountCurve(CountCurve.Mode.CONSTANT, "", new TreeMap<>(), 20, 0, 0, 100).chance(3, Map.of()), 1e-9);
        assertEquals(100.0, new CountCurve(CountCurve.Mode.CONSTANT, "", new TreeMap<>(), 500, 0, 0, 100).chance(3, Map.of()), 1e-9);
        assertEquals(30.0, new CountCurve(CountCurve.Mode.FORMULA, "x", new TreeMap<>(), 0, 0, 30, 100).chance(1, Map.of()), 1e-9);
    }

    @Test
    void brokenFormulaIsZero() {
        assertEquals(0.0, new CountCurve(CountCurve.Mode.FORMULA, "foo(", new TreeMap<>(), 0, 0, 0, 100).chance(1, Map.of()), 1e-9);
    }
}
