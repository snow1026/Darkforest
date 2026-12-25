package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostScalingTest {
    private static CostScaling of(CostScaling.Mode mode, List<Double> table, String formula, CostScaling.Round round, double min, double max) {
        return new CostScaling(mode, "locks", 5, 2, 2, table, formula, round, min, max);
    }

    private static double at(CostScaling s, int locks) {
        return s.apply(10, Map.of("locks", (double) locks, "enchants", 3.0));
    }

    @Test
    void add() {
        CostScaling s = of(CostScaling.Mode.ADD, List.of(1.0), "amount", CostScaling.Round.CEIL, 0, 0);
        assertEquals(10, at(s, 0));
        assertEquals(15, at(s, 1));
        assertEquals(25, at(s, 3));
    }

    @Test
    void multiplyWithCap() {
        CostScaling s = of(CostScaling.Mode.MULTIPLY, List.of(1.0), "amount", CostScaling.Round.CEIL, 0, 100);
        assertEquals(20, at(s, 1));
        assertEquals(80, at(s, 3));
        assertEquals(100, at(s, 4));
    }

    @Test
    void power() {
        CostScaling s = of(CostScaling.Mode.POWER, List.of(1.0), "amount", CostScaling.Round.CEIL, 0, 0);
        assertEquals(40, at(s, 1));
        assertEquals(90, at(s, 2));
    }

    @Test
    void tableClampsToLastValue() {
        CostScaling s = of(CostScaling.Mode.TABLE, List.of(1.0, 1.5, 3.0), "amount", CostScaling.Round.CEIL, 0, 0);
        assertEquals(15, at(s, 1));
        assertEquals(30, at(s, 2));
        assertEquals(30, at(s, 9));
    }

    @Test
    void formulaAndRounding() {
        CostScaling s = of(CostScaling.Mode.FORMULA, List.of(1.0), "amount + enchants * locks ^ 2", CostScaling.Round.FLOOR, 0, 0);
        assertEquals(13, at(s, 1));
        assertEquals(22, at(s, 2));
    }

    @Test
    void brokenFormulaIsNaN() {
        CostScaling s = of(CostScaling.Mode.FORMULA, List.of(1.0), "foo(", CostScaling.Round.CEIL, 0, 0);
        assertTrue(Double.isNaN(at(s, 1)));
    }

    @Test
    void noneIsIdentity() {
        assertTrue(CostScaling.NONE.isNone());
        assertEquals(10, at(CostScaling.NONE, 5));
    }
}
