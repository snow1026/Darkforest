package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CostServiceTest {
    @Test
    void tryChargeReturnsTrueOnlyWhenEveryCostIsTaken() {
        CostContext context = new CostContext(null, null, -1, "", 0, 0);

        assertTrue(CostService.tryCharge(List.of(spec(new TestCost(true, new AtomicInteger()))), context));
        assertFalse(CostService.tryCharge(List.of(spec(new TestCost(false, new AtomicInteger()))), context));
    }

    @Test
    void tryChargeRefundsEarlierCostsWhenLaterCostFails() {
        AtomicInteger refunds = new AtomicInteger();
        CostContext context = new CostContext(null, null, -1, "", 0, 0);

        assertFalse(CostService.tryCharge(List.of(spec(new TestCost(true, refunds)),
                spec(new TestCost(false, new AtomicInteger()))), context));
        assertEquals(1, refunds.get());
    }

    private static CostSpec spec(CostEntry entry) {
        return new CostSpec(entry, null, null);
    }

    private record TestCost(boolean succeeds, AtomicInteger refunds) implements CostEntry {
        @Override public String type() { return "test"; }
        @Override public String displayName() { return "test"; }
        @Override public String amountText() { return "1"; }
        @Override public boolean has(CostContext context) { return succeeds; }
        @Override public String haveText(CostContext context) { return "1"; }
        @Override public boolean take(CostContext context) { return succeeds; }
        @Override public void refund(CostContext context, double percent) { refunds.incrementAndGet(); }
    }
}