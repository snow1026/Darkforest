package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.core.common.math.Expr;
import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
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
@SuppressWarnings("PatternValidation")
public final class LoreParser {
    private static final Pattern TAG_NAME = Pattern.compile("[a-z0-9_-]+");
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
    public static Component parse(EnhanceEngine enhance, String template, LoreContext ctx, TagResolver... extra) {
        return EnhanceEngine.mm(template, resolver(enhance, ctx, extra));
    }

    public static TagResolver resolver(EnhanceEngine enhance, LoreContext ctx, TagResolver... extra) {
        LoreSpec spec = ctx.spec();
        int dec = spec.decimalsOrDefault();
        double value = ctx.value();

        Map<String, Double> vars = new HashMap<>();
        vars.put("value", value);
        vars.put("raw", ctx.rawValue());
        vars.put("level", (double) ctx.level());
        vars.put("max", (double) ctx.max());
        vars.put("req", (double) ctx.required());

        List<TagResolver> list = new ArrayList<>(Arrays.asList(extra));
        list.add(Placeholder.parsed("name", spec.name() != null ? spec.name() : ctx.effect().id()));
        list.add(Placeholder.parsed("unit", spec.unitOrEmpty()));
        list.add(Placeholder.unparsed("level", String.valueOf(ctx.level())));
        list.add(Placeholder.unparsed("max", String.valueOf(ctx.max())));
        list.add(Placeholder.unparsed("req", String.valueOf(ctx.required())));
        list.add(Placeholder.unparsed("group", ctx.rule().name()));
        list.add(Placeholder.unparsed("id", ctx.effect().id()));
        list.add(valueTag(value, dec));
        list.add(mathTag(vars, dec));
        list.add(colorTag("namecolor", nameColor(enhance, ctx)));
        list.add(colorTag("valuecolor", valueColor(enhance, ctx)));

        for (Map.Entry<String, Custom> en : CUSTOM.entrySet()) {
            try {
                String v = en.getValue().fn().apply(ctx);
                if (v != null) list.add(Placeholder.parsed(en.getKey(), v));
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
            list.add(Placeholder.unparsed(key, text));
            if (key.indexOf('-') >= 0) list.add(Placeholder.unparsed(key.replace('-', '_'), text));
        }
        return TagResolver.resolver(list);
    }

    private static TagResolver colorTag(String name, TextColor color) {
        return TagResolver.resolver(name, (args, context) -> Tag.styling(color));
    }

    /** 이름 색: 효과 lore.color > enhance.yml (특수 능력 lore.skills.color / 능력치 lore.stats.name-color) */
    private static TextColor nameColor(EnhanceEngine enhance, LoreContext ctx) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        String def = ctx.effect() instanceof EnhanceSkill ? cfg.skills().color() : cfg.stats().nameColor();
        return color(ctx.spec().color(), color(def, NamedTextColor.WHITE));
    }

    /** 수치 색: 효과 lore.value-color > enhance.yml lore.stats.value-color */
    private static TextColor valueColor(EnhanceEngine enhance, LoreContext ctx) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        return color(ctx.spec().valueColor(), color(cfg.stats().valueColor(), NamedTextColor.WHITE));
    }

    /** "light_purple", "#FF55FF" 같은 색 이름 해석. 잘못되면 def */
    public static TextColor color(String s, TextColor def) {
        if (s == null || s.isBlank()) return def;
        String t = s.trim().toLowerCase(Locale.ROOT);
        TextColor c = t.startsWith("#") ? TextColor.fromHexString(t) : NamedTextColor.NAMES.value(t);
        return c != null ? c : def;
    }

    private static TagResolver valueTag(double value, int defaultDecimals) {
        return TagResolver.resolver("value", (args, context) -> {
            int d = defaultDecimals;
            boolean sign = false;
            boolean pad = false;
            while (args.hasNext()) {
                String a = args.pop().value();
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
            return Tag.inserting(Component.text(number(value, d, sign, pad)));
        });
    }

    private static TagResolver mathTag(Map<String, Double> vars, int defaultDecimals) {
        return TagResolver.resolver("math", (args, context) -> {
            String expr = args.popOr("math 태그에는 식이 필요합니다.").value();
            int d = defaultDecimals;
            if (args.hasNext()) {
                try {
                    d = Integer.parseInt(args.pop().value());
                } catch (NumberFormatException ignored) { }
            }
            double r = Expr.eval(expr, vars);
            String text = Double.isNaN(r) || Double.isInfinite(r) ? "?" : number(r, d, false, false);
            return Tag.inserting(Component.text(text));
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
