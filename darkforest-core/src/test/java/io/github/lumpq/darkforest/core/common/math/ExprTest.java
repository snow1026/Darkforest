package io.github.lumpq.darkforest.core.common.math;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ExprTest {
    private static final Map<String, Double> V = Map.of("x", 3.0, "amount", 5.0, "locks", 2.0);

    private static void eq(double expected, String expr) {
        assertEquals(expected, Expr.eval(expr, V), 1e-9, expr);
    }

    @Test
    void arithmeticAndPrecedence() {
        eq(7, "1+2*3");
        eq(9, "(1+2)*3");
        eq(-4, "-2^2");
        eq(512, "2^3^2");
        eq(0.5, "2^-1");
        eq(1, "10%3");
        eq(1000, "1e3");
        eq(0.025, "2.5e-2");
    }

    @Test
    void functionsAndVariables() {
        eq(12.5, "100 / pow(2, x)");
        eq(11.25, "amount*pow(1.5,locks)");
        eq(1, "min(1,2,3)");
        eq(3, "max(1,2,3)");
        eq(2.57, "round(2.567,2)");
        eq(100, "clamp(150,0,100)");
        eq(7, "sqrt(16)+log2(8)");
        eq(6, "X*2");
    }

    @Test
    void comparisonsAndLogic() {
        eq(10, "if(x>2,10,20)");
        eq(1, "x>=3 && locks==2");
        eq(1, "!(x>5)");
    }

    @Test
    void invalidExpressionsAreNaN() {
        assertTrue(Double.isNaN(Expr.eval("1/0", V)));
        assertTrue(Double.isNaN(Expr.eval("foo+1", V)));
        assertTrue(Double.isNaN(Expr.eval("1 +", V)));
        assertTrue(Double.isNaN(Expr.eval("!".repeat(1000) + "1", V)));
        assertTrue(Double.isNaN(Expr.eval("1".repeat(2049), V)));
    }

    @Test
    void validateReportsUnknownNames() {
        assertNull(Expr.validate("amount*pow(1.5,locks)", Set.of("amount", "locks")));
        assertNotNull(Expr.validate("amount*foo", Set.of("amount")));
        assertNotNull(Expr.validate("min()", Set.of()));
    }
}
