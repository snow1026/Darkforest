package io.github.lumpq.darkforest.force.lore;

import java.util.Locale;
import java.util.Map;

/** lore 의 <math:'식'> 태그용 작은 수식 계산기: + - * / % ( ), 변수, min max pow floor ceil round abs */
final class Expr {
    private final String s;
    private final Map<String, Double> vars;
    private int pos;

    private Expr(String s, Map<String, Double> vars) {
        this.s = s;
        this.vars = vars;
    }

    /** 계산에 실패하면 NaN */
    static double eval(String expr, Map<String, Double> vars) {
        try {
            Expr e = new Expr(expr, vars);
            double v = e.expr();
            e.skip();
            return e.pos == e.s.length() ? v : Double.NaN;
        } catch (RuntimeException ex) {
            return Double.NaN;
        }
    }

    private void skip() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++;
    }

    private boolean eat(char c) {
        skip();
        if (pos < s.length() && s.charAt(pos) == c) {
            pos++;
            return true;
        }
        return false;
    }

    private double expr() {
        double v = term();
        while (true) {
            if (eat('+')) v += term();
            else if (eat('-')) v -= term();
            else return v;
        }
    }

    private double term() {
        double v = unary();
        while (true) {
            if (eat('*')) {
                v *= unary();
            } else if (eat('/')) {
                double d = unary();
                v = d == 0 ? Double.NaN : v / d;
            } else if (eat('%')) {
                double d = unary();
                v = d == 0 ? Double.NaN : v % d;
            } else {
                return v;
            }
        }
    }

    private double unary() {
        if (eat('-')) return -unary();
        if (eat('+')) return unary();
        return primary();
    }

    private double primary() {
        skip();
        if (eat('(')) {
            double v = expr();
            if (!eat(')')) throw new IllegalStateException("')' 필요");
            return v;
        }
        int start = pos;
        if (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) {
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            return Double.parseDouble(s.substring(start, pos));
        }
        while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)) || s.charAt(pos) == '_')) pos++;
        if (pos == start) throw new IllegalStateException("식 오류");
        String name = s.substring(start, pos).toLowerCase(Locale.ROOT);

        if (eat('(')) {
            double a = expr();
            double b = Double.NaN;
            if (eat(',')) b = expr();
            if (!eat(')')) throw new IllegalStateException("')' 필요");
            return switch (name) {
                case "min" -> Math.min(a, b);
                case "max" -> Math.max(a, b);
                case "pow" -> Math.pow(a, b);
                case "floor" -> Math.floor(a);
                case "ceil" -> Math.ceil(a);
                case "round" -> Math.round(a);
                case "abs" -> Math.abs(a);
                default -> throw new IllegalStateException("알 수 없는 함수: " + name);
            };
        }
        Double v = vars.get(name);
        if (v == null) throw new IllegalStateException("알 수 없는 변수: " + name);
        return v;
    }
}
