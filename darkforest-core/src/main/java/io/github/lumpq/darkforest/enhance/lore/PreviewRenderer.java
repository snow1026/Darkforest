package io.github.lumpq.darkforest.enhance.lore;

import io.github.lumpq.darkforest.enhance.Enhance;
import io.github.lumpq.darkforest.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.enhance.api.EnhanceApiEngine;
import io.github.lumpq.darkforest.enhance.api.*;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 강화 창에 표시할 "다음 강화" 미리보기 줄: 확률, 능력치 변화(현재 -> 다음), 해금 예정 특수 능력 */
public final class PreviewRenderer {
    private PreviewRenderer() {}

    // ------------------------------------------------------------ 확률
    public static List<Component> chanceLines(EnhanceConfig.Chance c, int level, int max) {
        EnhanceConfig.PreviewCfg p = Enhance.config().preview();
        TagResolver res = TagResolver.resolver(
                Placeholder.unparsed("success", LoreParser.number(c.success(), 2, false, false)),
                Placeholder.unparsed("fail", LoreParser.number(c.fail(), 2, false, false)),
                Placeholder.unparsed("down", LoreParser.number(c.down(), 2, false, false)),
                Placeholder.unparsed("destroy", LoreParser.number(c.destroy(), 2, false, false)),
                Placeholder.unparsed("level", String.valueOf(level)),
                Placeholder.unparsed("next", String.valueOf(level + 1)),
                Placeholder.unparsed("max", String.valueOf(max)));
        List<Component> out = new ArrayList<>();
        add(out, p.success(), c.success(), p.hideZeroChances(), res);
        add(out, p.fail(), c.fail(), p.hideZeroChances(), res);
        add(out, p.down(), c.down(), p.hideZeroChances(), res);
        add(out, p.destroy(), c.destroy(), p.hideZeroChances(), res);
        return out;
    }

    private static void add(List<Component> out, String template, double value, boolean hideZero, TagResolver res) {
        if (template == null || template.isBlank()) return;
        if (hideZero && value <= 0) return;
        out.add(Enhance.mm(template, res));
    }

    // ------------------------------------------------------------ 능력치 변화 (현재 -> 다음 단계)
    public static List<Component> statLines(EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceRule apiRule = EnhanceApiEngine.toApiRule(rule);
        EnhanceConfig.PreviewCfg p = Enhance.config().preview();
        if (p.statLine().isBlank()) return List.of();
        int next = level + 1;
        List<Component> out = new ArrayList<>();
        for (EnhanceStat stat : orderedStats(Enhance.config().lore().stats().order())) {
            if (!stat.enabled()) continue;
            Binding b = stat.bindingFor(rule.name());
            if (b == null || !b.enabled() || b.lore().shown()) continue;

            Active cur = stat.active(apiRule, level);
            Active nxt = stat.active(apiRule, next);
            if (nxt == null) continue;                       // 다음 단계에서도 적용되지 않는 능력치

            double scale = b.lore().scaleOrOne();
            double cv = cur == null ? 0 : cur.value() * scale;
            double nv = nxt.value() * scale;
            if (!p.statShowUnchanged() && Math.abs(nv - cv) < 1e-9) continue;

            int dec = b.lore().decimalsOrDefault();
            LoreContext ctx = new LoreContext(apiRule, level, rule.maxLevel(), item, stat, b, cur);
            out.add(LoreParser.parse(p.statLine(), ctx,
                    Placeholder.unparsed("cur", LoreParser.number(cv, dec, false, false)),
                    Placeholder.unparsed("next", LoreParser.number(nv, dec, false, false)),
                    Placeholder.unparsed("diff", LoreParser.number(nv - cv, dec, true, false)),
                    Placeholder.unparsed("next-level", String.valueOf(next))));
        }
        return out;
    }

    // ------------------------------------------------------------ 다음 강화에서 해금되는 특수 능력
    public static List<Component> skillLines(EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceRule apiRule = EnhanceApiEngine.toApiRule(rule);
        EnhanceConfig.PreviewCfg p = Enhance.config().preview();
        if (!p.skillEnabled()) return List.of();
        int next = level + 1;
        EnhanceConfig.LoreCfg.Skills sc = Enhance.config().lore().skills();
        List<Component> out = new ArrayList<>();
        for (EnhanceSkill skill : orderedSkills(sc.order())) {
            if (!skill.enabled()) continue;
            Binding b = skill.bindingFor(rule.name());
            if (b == null || !b.enabled() || b.lore().shown()) continue;

            Active cur = skill.active(apiRule, level);
            Active nxt = skill.active(apiRule, next);
            boolean unlock = cur == null && nxt != null;
            if (!unlock && !(cur != null && p.skillShowActive())) continue;

            LoreContext ctx = new LoreContext(apiRule, level, rule.maxLevel(), item, skill, b, cur != null ? cur : nxt);
            String tpl = unlock ? p.skillLine() : p.skillActiveLine();
            if (!tpl.isBlank()) out.add(LoreParser.parse(tpl, ctx));
            if (p.skillShowDescription()) {
                for (String d : b.lore().descriptionOrEmpty()) {
                    Component dc = LoreParser.parse(d, ctx);
                    String wrap = sc.descriptionLine();
                    out.add(wrap.isBlank() ? dc : LoreParser.parse(wrap, ctx, Placeholder.component("desc", dc)));
                }
            }
        }
        return out;
    }

    private static List<EnhanceStat> orderedStats(List<String> order) {
        List<EnhanceStat> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            EnhanceStat s = EnhanceApiEngine.stat(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (EnhanceStat s : EnhanceApiEngine.stats()) if (seen.add(s.id())) out.add(s);
        return out;
    }

    private static List<EnhanceSkill> orderedSkills(List<String> order) {
        List<EnhanceSkill> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            EnhanceSkill s = EnhanceApiEngine.skill(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (EnhanceSkill s : EnhanceApiEngine.skills()) if (seen.add(s.id())) out.add(s);
        return out;
    }
}
