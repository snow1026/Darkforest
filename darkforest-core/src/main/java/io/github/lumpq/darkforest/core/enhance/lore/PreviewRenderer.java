package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.enhance.*;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** 강화 창에 표시할 "다음 강화" 미리보기 줄: 확률, 능력치 변화(현재 -> 다음), 해금 예정 특수 능력 */
public final class PreviewRenderer {
    private PreviewRenderer() {}

    // ------------------------------------------------------------ 확률
    public static List<String> chanceLines(EnhanceEngine enhance, EnhanceChance c, int level, int max) {
        EnhanceConfig.PreviewCfg p = enhance.config().preview();
        Var res = Var.all(
                Var.text("success", LoreParser.number(c.success(), 2, false, false)),
                Var.text("fail", LoreParser.number(c.fail(), 2, false, false)),
                Var.text("down", LoreParser.number(c.down(), 2, false, false)),
                Var.text("destroy", LoreParser.number(c.destroy(), 2, false, false)),
                Var.text("level", String.valueOf(level)),
                Var.text("next", String.valueOf(level + 1)),
                Var.text("max", String.valueOf(max)));
        List<String> out = new ArrayList<>();
        add(out, p.success(), c.success(), p.hideZeroChances(), res);
        add(out, p.fail(), c.fail(), p.hideZeroChances(), res);
        add(out, p.down(), c.down(), p.hideZeroChances(), res);
        add(out, p.destroy(), c.destroy(), p.hideZeroChances(), res);
        return out;
    }

    private static void add(List<String> out, String template, double value, boolean hideZero, Var res) {
        if (template == null || template.isBlank()) return;
        if (hideZero && value <= 0) return;
        out.add(Mini.mm(template, res));
    }

    // ------------------------------------------------------------ 능력치 변화 (현재 -> 다음 단계)
    public static List<String> statLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceConfig.PreviewCfg p = enhance.config().preview();
        if (p.statLine().isBlank()) return List.of();
        int next = level + 1;
        List<String> out = new ArrayList<>();
        for (EnhanceStat stat : LoreRenderer.orderedStats(enhance.config().lore().stats().order())) {
            if (!stat.enabled()) continue;
            Binding b = stat.bindingFor(rule.name());
            if (b == null || !b.enabled() || !b.lore().shown()) continue;

            Active cur = stat.active(rule, level);
            Active nxt = stat.active(rule, next);
            if (nxt == null) continue;                       // 다음 단계에서도 적용되지 않는 능력치

            double scale = b.lore().scaleOrOne();
            double cv = cur == null ? 0 : cur.value() * scale;
            double nv = nxt.value() * scale;
            if (!p.statShowUnchanged() && Math.abs(nv - cv) < 1e-9) continue;

            int dec = b.lore().decimalsOrDefault();
            LoreContext ctx = new LoreContext(rule, level, rule.maxLevel(), item, stat, b, cur);
            out.add(LoreParser.parse(enhance, p.statLine(), ctx,
                    Var.text("cur", LoreParser.number(cv, dec, false, false)),
                    Var.text("next", LoreParser.number(nv, dec, false, false)),
                    Var.text("diff", LoreParser.number(nv - cv, dec, true, false)),
                    Var.text("next-level", String.valueOf(next))));
        }
        return out;
    }

    // ------------------------------------------------------------ 다음 강화에서 해금되는 특수 능력
    public static List<String> skillLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceConfig.PreviewCfg p = enhance.config().preview();
        if (!p.skillEnabled()) return List.of();
        int next = level + 1;
        EnhanceConfig.LoreCfg.Skills sc = enhance.config().lore().skills();
        List<String> out = new ArrayList<>();
        for (EnhanceSkill skill : LoreRenderer.orderedSkills(sc.order())) {
            if (!skill.enabled()) continue;
            Binding b = skill.bindingFor(rule.name());
            if (b == null || !b.enabled() || !b.lore().shown()) continue;

            Active cur = skill.active(rule, level);
            Active nxt = skill.active(rule, next);
            boolean unlock = cur == null && nxt != null;
            if (!unlock && !(cur != null && p.skillShowActive())) continue;

            LoreContext ctx = new LoreContext(rule, level, rule.maxLevel(), item, skill, b, cur != null ? cur : nxt);
            String tpl = unlock ? p.skillLine() : p.skillActiveLine();
            if (!tpl.isBlank()) out.add(LoreParser.parse(enhance, tpl, ctx));
            if (p.skillShowDescription()) {
                for (String d : b.lore().descriptionOrEmpty()) {
                    String dc = LoreParser.parse(enhance, d, ctx);
                    String wrap = sc.descriptionLine();
                    out.add(wrap.isBlank() ? dc : LoreParser.parse(enhance, wrap, ctx, Var.mini("desc", dc)));
                }
            }
        }
        return out;
    }

}
