package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.core.common.math.Expr;
import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * lore 템플릿 파서 (MiniMessage 기반).
 *  치환자 : <name> <unit> <value> <level> <max> <req> <group> <id>, 효과 설정값(<ticks> <percent> ...), 외부 등록 치환자
 *  <value:옵션>        옵션: 숫자(소수 자리수) | int | sign | pad       예) <value:1:sign>
 *  <math:'식':자리수>  식 변수: value raw level max req + 설정값(하이픈 -> 밑줄)   예) <math:'duration_ticks/20':1>
 *  <namecolor>...</namecolor> / <valuecolor>...</valuecolor>  효과 설정(lore.color / lore.value-color)의 색을 적용
 */
@SuppressWarnings("unused")
public final class LoreParser {
    private static final Pattern TAG_NAME = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern HEX = Pattern.compile("#[0-9a-f]{6}");
    private static final Set<String> COLORS = Set.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white");
    private static final Set<String> BUILTIN = Set.of("name", "unit", "level", "max", "req", "group", "id", "value", "math", "desc", "namecolor", "valuecolor");

    private record Custom(Plugin owner, Function<LoreContext, String> fn) {}

    private static final Map<String, Custom> CUSTOM = new ConcurrentHashMap<>();

    private LoreParser() {}

    /** 외부 치환자 등록: <이름> 으로 사용. fn 이 반환한 문자열은 MiniMessage 로 해석됨 */
    public static void register(Plugin owner, String name, Function<LoreContext, String> fn) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!TAG_NAME.matcher(key).matches() || BUILTIN.contains(key)) {
            throw new IllegalArgumentException("사용할 수 없는 치환자 이름: " + name);
        }
        CUSTOM.put(key, new Custom(owner, fn));
    }

    public static void unregisterAll(Plugin owner) {
        CUSTOM.values().removeIf(c -> c.owner() == owner);
    }

    /** extra 치환자가 가장 우선 */
    public static String parse(EnhanceEngine enhance, String template, LoreContext ctx, Var... extra) {
        return Mini.mm(colored(template, "namecolor", nameColor(enhance, ctx), "valuecolor", valueColor(enhance, ctx)), resolver(enhance, ctx, extra));
    }

    public static Var resolver(EnhanceEngine enhance, LoreContext ctx, Var... extra) {
        LoreSpec spec = ctx.spec();
        int dec = spec.decimalsOrDefault();
        double value = ctx.value();

        Map<String, Double> vars = new HashMap<>();
        vars.put("value", value);
        vars.put("raw", ctx.rawValue());
        vars.put("level", (double) ctx.level());
        vars.put("max", (double) ctx.max());
        vars.put("req", (double) ctx.required());

        List<Var> list = new ArrayList<>(Arrays.asList(extra));
        list.add(Var.mini("name", spec.name() != null ? spec.name() : ctx.effect().id()));
        list.add(Var.mini("unit", spec.unitOrEmpty()));
        list.add(Var.text("level", String.valueOf(ctx.level())));
        list.add(Var.text("max", String.valueOf(ctx.max())));
        list.add(Var.text("req", String.valueOf(ctx.required())));
        list.add(Var.text("group", ctx.rule().name()));
        list.add(Var.text("id", ctx.effect().id()));
        list.add(valueTag(value, dec));
        list.add(mathTag(vars, dec));
        for (Map.Entry<String, Custom> en : CUSTOM.entrySet()) {
            try {
                String v = en.getValue().fn().apply(ctx);
                if (v != null) list.add(Var.mini(en.getKey(), v));
            } catch (RuntimeException ignored) { }
        }

        for (Map.Entry<String, Object> en : ctx.binding().params().entrySet()) {
            String key = en.getKey().toLowerCase(Locale.ROOT);
            if (!TAG_NAME.matcher(key).matches() || BUILTIN.contains(key)) continue;
            Object v = en.getValue();
            String text;
            if (v instanceof Number n) {
                double d = n.doubleValue();
                text = number(d, dec, false, false);
                vars.put(key.replace('-', '_'), d);
            } else {
                text = String.valueOf(v);
            }
            list.add(Var.text(key, text));
            if (key.indexOf('-') >= 0) list.add(Var.text(key.replace('-', '_'), text));
        }
        return Var.all(list);
    }

    /** 이름 색: 효과 lore.color > enhance.yml (특수 능력 lore.skills.color / 능력치 lore.stats.name-color) */
    private static String nameColor(EnhanceEngine enhance, LoreContext ctx) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        String def = ctx.effect() instanceof EnhanceSkill ? cfg.skills().color() : cfg.stats().nameColor();
        return color(ctx.spec().color(), color(def, "white"));
    }

    /** 수치 색: 효과 lore.value-color > enhance.yml lore.stats.value-color */
    private static String valueColor(EnhanceEngine enhance, LoreContext ctx) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        return color(ctx.spec().valueColor(), color(cfg.stats().valueColor(), "white"));
    }

    /** 여닫는 색 태그(<namecolor>...</namecolor>)를 MiniMessage 색 태그로 바꿈 */
    private static String colored(String template, String... tags) {
        for (int i = 0; i < tags.length; i += 2) {
            template = template.replace("<" + tags[i] + ">", "<color:" + tags[i + 1] + ">").replace("</" + tags[i] + ">", "</color>");
        }
        return template;
    }

    /** "light_purple", "#FF55FF" 같은 색 이름 해석. 잘못되면 def */
    public static String color(String s, String def) {
        if (s == null || s.isBlank()) return def;
        String t = s.trim().toLowerCase(Locale.ROOT);
        return HEX.matcher(t).matches() || COLORS.contains(t) ? t : def;
    }

    private static Var valueTag(double value, int defaultDecimals) {
        return Var.tag("value", args -> {
            int d = defaultDecimals;
            boolean sign = false;
            boolean pad = false;
            for (String a : args) {
                switch (a) {
                    case "sign" -> sign = true;
                    case "pad" -> pad = true;
                    case "int" -> d = 0;
                    default -> {
                        try {
                            d = Integer.parseInt(a);
                        } catch (NumberFormatException ignored) { }
                    }
                }
            }
            return number(value, d, sign, pad);
        });
    }

    private static Var mathTag(Map<String, Double> vars, int defaultDecimals) {
        return Var.tag("math", args -> {
            if (args.isEmpty()) return "?";
            String expr = args.getFirst();
            int d = defaultDecimals;
            if (args.size() > 1) {
                try {
                    d = Integer.parseInt(args.get(1));
                } catch (NumberFormatException ignored) { }
            }
            double r = Expr.eval(expr, vars);
            return number(r, d, false, false);
        });
    }

    /** 숫자 서식: 소수 자리수(반올림), 뒤쪽 0 제거(pad 면 유지), sign 이면 양수에 + 표기 */
    public static String number(double v, int decimals, boolean sign, boolean pad) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "?";
        BigDecimal bd = BigDecimal.valueOf(v).setScale(Math.max(0, decimals), RoundingMode.HALF_UP);
        if (!pad) bd = bd.stripTrailingZeros();
        String s = bd.toPlainString();
        if (sign && bd.signum() >= 0) s = "+" + s;
        return s;
    }
}
