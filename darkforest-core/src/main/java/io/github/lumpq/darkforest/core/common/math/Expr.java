package io.github.lumpq.darkforest.core.common.math;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleSupplier;

/**
 * 설정 파일용 작은 수식 계산기 (lore 의 <math:'식'> 태그, 비용 증가식, 인챈트 슬롯 확률식 등에 공용 사용).
 * <p>
 * 연산자 : + - * / % ^(거듭제곱, 오른쪽 결합)  ( )  단항 - +
 *          비교 < <= > >= == !=  /  논리 && || !   (참 = 1, 거짓 = 0)
 * 함수   : min(a,b,...) max(a,b,...) pow(a,b) sqrt cbrt abs floor ceil round(a[,자리수]) sign
 *          log(자연로그) log10 log2 exp sin cos tan mod(a,b) hypot(a,b) clamp(값,최소,최대) if(조건,참값,거짓값)
 * 상수   : pi, e  (같은 이름의 변수가 있으면 변수가 우선)
 * 변수   : 호출하는 쪽이 넘겨준 이름들 (대소문자 구분 안 함)
 */
public final class Expr {
    private static final int MAX_EXPRESSION_LENGTH = 2048;
    private static final int MAX_NESTING_DEPTH = 64;

    private final String s;
    private final Map<String, Double> vars;
    private int pos;
    private int depth;

    private Expr(String s, Map<String, Double> vars) {
        this.s = s;
        this.vars = vars;
    }

    /** 계산에 실패하면(문법 오류, 0으로 나누기 등) NaN */
    public static double eval(String expr, Map<String, Double> vars) {
        try {
            return evalOrThrow(expr, vars);
        } catch (RuntimeException ex) {
            return Double.NaN;
        }
    }

    /**
     * 식의 문법과 변수 이름을 검사합니다. 올바르면 null, 아니면 오류 설명.
     * (모든 변수를 1 로 놓고 계산해 보므로 0으로 나누기 같은 값 오류는 오류로 보지 않습니다.)
     */
    public static String validate(String expr, Set<String> variableNames) {
        Map<String, Double> vars = new java.util.HashMap<>();
        for (String v : variableNames) vars.put(v.toLowerCase(Locale.ROOT), 1.0);
        try {
            evalOrThrow(expr, vars);
            return null;
        } catch (RuntimeException ex) {
            return ex.getMessage() == null ? "식 오류" : ex.getMessage();
        }
    }

    private static double evalOrThrow(String expr, Map<String, Double> vars) {
        if (expr == null) throw new IllegalArgumentException("식이 비어 있습니다.");
        if (expr.length() > MAX_EXPRESSION_LENGTH) throw new IllegalArgumentException("식이 너무 깁니다.");
        Map<String, Double> lower = new java.util.HashMap<>();
        for (Map.Entry<String, Double> en : vars.entrySet()) lower.put(en.getKey().toLowerCase(Locale.ROOT), en.getValue());
        Expr e = new Expr(expr, lower);
        double v = e.or();
        e.skip();
        if (e.pos != e.s.length()) throw new IllegalStateException("해석할 수 없는 부분: '" + e.s.substring(e.pos) + "'");
        return v;
    }

    // ------------------------------------------------------------ 파서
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

    /** 다음이 정확히 op(두 글자 연산자)인지 확인하고 먹음 */
    private boolean eat(String op) {
        skip();
        if (s.startsWith(op, pos)) {
            pos += op.length();
            return true;
        }
        return false;
    }

    private static boolean truth(double v) { return !Double.isNaN(v) && v != 0; }

    private double nested(DoubleSupplier expression) {
        if (depth >= MAX_NESTING_DEPTH) throw new IllegalStateException("식의 중첩이 너무 깊습니다.");
        depth++;
        try {
            return expression.getAsDouble();
        } finally {
            depth--;
        }
    }

    private double or() {
        double v = and();
        while (eat("||")) {
            double r = and();
            v = (truth(v) || truth(r)) ? 1 : 0;
        }
        return v;
    }

    private double and() {
        double v = cmp();
        while (eat("&&")) {
            double r = cmp();
            v = (truth(v) && truth(r)) ? 1 : 0;
        }
        return v;
    }

    private double cmp() {
        double v = expr();
        while (true) {
            if (eat("<=")) v = v <= expr() ? 1 : 0;
            else if (eat(">=")) v = v >= expr() ? 1 : 0;
            else if (eat("==")) v = v == expr() ? 1 : 0;
            else if (eat("!=")) v = v != expr() ? 1 : 0;
            else if (eat('<')) v = v < expr() ? 1 : 0;
            else if (eat('>')) v = v > expr() ? 1 : 0;
            else return v;
        }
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

    /** -2^2 = -4 가 되도록 단항 부호는 거듭제곱보다 낮은 우선순위 */
    private double unary() {
        skip();
        if (pos < s.length() && s.charAt(pos) == '!' && !s.startsWith("!=", pos)) {
            pos++;
            return truth(nested(this::unary)) ? 0 : 1;
        }
        if (eat('-')) return -nested(this::unary);
        if (eat('+')) return nested(this::unary);
        return power();
    }

    private double power() {
        double base = primary();
        if (eat('^')) return Math.pow(base, nested(this::unary));   // 오른쪽 결합, 2^-1 허용
        return base;
    }

    private double primary() {
        skip();
        if (eat('(')) {
            double v = nested(this::or);
            if (!eat(')')) throw new IllegalStateException("')' 필요");
            return v;
        }
        int start = pos;
        if (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) {
            while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            if (pos < s.length() && s.charAt(pos) == '.') {
                pos++;
                while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
            }
            if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                int exponentPosition = pos++;
                if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                int exponentDigits = pos;
                while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
                if (pos == exponentDigits) throw new IllegalStateException("지수 표기가 올바르지 않습니다 (위치 " + exponentPosition + ")");
            }
            return Double.parseDouble(s.substring(start, pos));
        }
        while (pos < s.length() && (Character.isLetterOrDigit(s.charAt(pos)) || s.charAt(pos) == '_')) pos++;
        if (pos == start) throw new IllegalStateException("식 오류 (위치 " + pos + ")");
        String name = s.substring(start, pos).toLowerCase(Locale.ROOT);

        if (eat('(')) {
            double[] a = new double[8];
            int n = 0;
            if (!eat(')')) {
                do {
                    if (n == a.length) throw new IllegalStateException("인자가 너무 많습니다: " + name);
                    a[n++] = nested(this::or);
                } while (eat(','));
                if (!eat(')')) throw new IllegalStateException("')' 필요");
            }
            return call(name, a, n);
        }
        Double v = vars.get(name);
        if (v != null) return v;
        return switch (name) {
            case "pi" -> Math.PI;
            case "e" -> Math.E;
            default -> throw new IllegalStateException("알 수 없는 변수: " + name);
        };
    }

    private static double call(String name, double[] a, int n) {
        switch (name) {
            case "min", "max" -> {
                need(name, n, 1, 8);
                double r = a[0];
                for (int i = 1; i < n; i++) r = name.equals("min") ? Math.min(r, a[i]) : Math.max(r, a[i]);
                return r;
            }
            case "pow" -> { need(name, n, 2, 2); return Math.pow(a[0], a[1]); }
            case "sqrt" -> { need(name, n, 1, 1); return Math.sqrt(a[0]); }
            case "cbrt" -> { need(name, n, 1, 1); return Math.cbrt(a[0]); }
            case "abs" -> { need(name, n, 1, 1); return Math.abs(a[0]); }
            case "floor" -> { need(name, n, 1, 1); return Math.floor(a[0]); }
            case "ceil" -> { need(name, n, 1, 1); return Math.ceil(a[0]); }
            case "round" -> {
                need(name, n, 1, 2);
                if (n == 1) return Math.round(a[0]);
                double f = Math.pow(10, a[1]);
                return Math.round(a[0] * f) / f;
            }
            case "sign" -> { need(name, n, 1, 1); return Math.signum(a[0]); }
            case "log", "ln" -> { need(name, n, 1, 1); return Math.log(a[0]); }
            case "log10" -> { need(name, n, 1, 1); return Math.log10(a[0]); }
            case "log2" -> { need(name, n, 1, 1); return Math.log(a[0]) / Math.log(2); }
            case "exp" -> { need(name, n, 1, 1); return Math.exp(a[0]); }
            case "sin" -> { need(name, n, 1, 1); return Math.sin(a[0]); }
            case "cos" -> { need(name, n, 1, 1); return Math.cos(a[0]); }
            case "tan" -> { need(name, n, 1, 1); return Math.tan(a[0]); }
            case "hypot" -> { need(name, n, 2, 2); return Math.hypot(a[0], a[1]); }
            case "mod" -> { need(name, n, 2, 2); return a[1] == 0 ? Double.NaN : a[0] % a[1]; }
            case "clamp" -> { need(name, n, 3, 3); return Math.clamp(a[0], a[1], a[2]); }
            case "if" -> { need(name, n, 3, 3); return truth(a[0]) ? a[1] : a[2]; }
            default -> throw new IllegalStateException("알 수 없는 함수: " + name);
        }
    }

    private static void need(String name, int n, int min, int max) {
        if (n < min || n > max) {
            throw new IllegalStateException(name + " 의 인자 개수가 올바르지 않습니다 (" + (min == max ? min : min + "~" + max) + "개 필요)");
        }
    }
}
