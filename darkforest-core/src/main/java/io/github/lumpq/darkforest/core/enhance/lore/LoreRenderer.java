package io.github.lumpq.darkforest.core.enhance.lore;

import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSection;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 강화 정보 lore 블록(레벨 줄 + 능력치 + 특수 능력)을 만듭니다. */
public final class LoreRenderer {

    /** 외부 플러그인이 만드는 lore 섹션. enhance.yml 의 lore.layout 에 이름을 적으면 표시됨 */
    private record Reg(Plugin owner, LoreSection section) {}

    private static final Map<String, Reg> SECTIONS = new ConcurrentHashMap<>();

    private LoreRenderer() {}

    public static void registerSection(Plugin owner, String name, LoreSection section) {
        SECTIONS.put(name.toLowerCase(Locale.ROOT), new Reg(owner, section));
    }

    public static void unregisterAll(Plugin owner) {
        SECTIONS.values().removeIf(r -> r.owner() == owner);
    }

    // ------------------------------------------------------------ 블록 생성
    public static List<Component> build(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        List<List<Component>> sections = new ArrayList<>();

        for (String name : cfg.layout()) {
            String n = name.toLowerCase(Locale.ROOT);
            List<Component> lines;
            switch (n) {
                case "level" -> lines = List.of(enhance.levelLine(level, rule.maxLevel()));
                case "stats" -> lines = cfg.enabled() ? statLines(enhance, rule, level, item, cfg) : List.of();
                case "skills" -> lines = cfg.enabled() ? skillLines(enhance, rule, level, item, cfg) : List.of();
                default -> {
                    Reg reg = SECTIONS.get(n);
                    lines = reg == null ? List.of() : reg.section().render(rule, level, item);
                }
            }
            if (lines != null && !lines.isEmpty()) sections.add(lines);
        }

        List<Component> out = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            if (i > 0 && !cfg.separator().isEmpty()) out.add(EnhanceEngine.mm(cfg.separator()));
            out.addAll(sections.get(i));
        }
        return out;
    }

    private static List<Component> statLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item, EnhanceConfig.LoreCfg cfg) {
        EnhanceConfig.LoreCfg.Stats sc = cfg.stats();
        if (!sc.enabled()) return List.of();
        if (sc.vanilla().enabled()) return vanillaStatLines(enhance, rule, level, item, sc);
        List<Component> out = new ArrayList<>();
        for (EnhanceStat stat : orderedStats(sc.order())) {
            LoreContext ctx = context(stat, rule, level, item);
            if (ctx == null || !ctx.spec().shown()) continue;
            if (ctx.locked() && !sc.showLocked()) continue;
            if (!ctx.locked() && !sc.showZero() && Math.abs(ctx.rawValue()) < 1e-9) continue;
            out.addAll(stat.loreLines(ctx));
        }
        if (!out.isEmpty() && !sc.header().isEmpty()) out.addFirst(header(sc.header(), rule, level));
        return out;
    }

    /** lore.stats.mode: minecraft - 바닐라 속성 툴팁 모양 + attribute 로 표현할 수 없는 능력치는 기존 형식으로 아래에 표시 */
    private static List<Component> vanillaStatLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item,
                                                    EnhanceConfig.LoreCfg.Stats sc) {
        List<Component> out = new ArrayList<>(VanillaRenderer.render(enhance, rule, level, item));
        for (EnhanceStat stat : orderedStats(sc.order())) {
            LoreContext ctx = context(stat, rule, level, item);
            if (ctx == null || ctx.locked() || !ctx.spec().shown()) continue;
            if (!stat.vanillaMods(ctx.active()).isEmpty()) {
                if (VanillaRenderer.isBonusDamage(enhance, rule, stat) && Math.abs(ctx.rawValue()) >= 1e-9) {
                    out.add(LoreParser.parse(enhance, sc.vanilla().bonusLine(), ctx));
                }
                continue;
            }
            if (!sc.vanilla().extraLines()) continue;
            if (!sc.showZero() && Math.abs(ctx.rawValue()) < 1e-9) continue;
            out.addAll(stat.loreLines(ctx));
        }
        return out;
    }

    private static List<Component> skillLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int level, ItemStack item, EnhanceConfig.LoreCfg cfg) {
        EnhanceConfig.LoreCfg.Skills sc = cfg.skills();
        if (!sc.enabled()) return List.of();
        List<Component> out = new ArrayList<>();
        for (EnhanceSkill skill : orderedSkills(sc.order())) {
            LoreContext ctx = context(skill, rule, level, item);
            if (ctx == null || !ctx.spec().shown()) continue;
            if (ctx.locked() && !sc.showLocked()) continue;
            out.addAll(skill.loreLines(ctx));
        }
        if (!out.isEmpty() && !sc.header().isEmpty()) out.addFirst(header(sc.header(), rule, level));
        return out;
    }

    private static Component header(String template, EnhanceConfig.Rule rule, int level) {
        return EnhanceEngine.mm(template, Placeholder.unparsed("level", String.valueOf(level)),
                Placeholder.unparsed("max", String.valueOf(rule.maxLevel())));
    }

    private static LoreContext context(EnhanceEffect effect, EnhanceConfig.Rule rule, int level, ItemStack item) {
        if (!effect.enabled()) return null;
        Binding b = effect.bindingFor(rule.name());
        if (b == null || !b.enabled()) return null;
        return new LoreContext(rule, level, rule.maxLevel(), item, effect, b, effect.active(rule, level));
    }

    static List<EnhanceStat> orderedStats(List<String> order) {
        List<EnhanceStat> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            EnhanceStat s = EnhanceApi.get().stat(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (EnhanceStat s : EnhanceApi.get().stats()) if (seen.add(s.id())) out.add(s);
        return out;
    }

    static List<EnhanceSkill> orderedSkills(List<String> order) {
        List<EnhanceSkill> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            EnhanceSkill s = EnhanceApi.get().skill(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (EnhanceSkill s : EnhanceApi.get().skills()) if (seen.add(s.id())) out.add(s);
        return out;
    }

    // ------------------------------------------------------------ 기본 줄 형식 (EnhanceEffect#loreLines 의 기본 구현)
    public static List<Component> defaultLines(EnhanceEngine enhance, EnhanceEffect effect, LoreContext ctx) {
        EnhanceConfig.LoreCfg cfg = enhance.config().lore();
        LoreSpec spec = ctx.spec();
        List<Component> out = new ArrayList<>();

        if (effect instanceof EnhanceSkill) {
            EnhanceConfig.LoreCfg.Skills sc = cfg.skills();
            String tpl = ctx.locked() ? first(spec.lockedLine(), sc.lockedLine()) : first(spec.line(), sc.line());
            if (!tpl.isBlank()) out.add(LoreParser.parse(enhance, tpl, ctx));
            boolean desc = ctx.locked() ? sc.lockedShowDescription() : sc.showDescription();
            if (desc) {
                for (String d : spec.descriptionOrEmpty()) {
                    Component dc = LoreParser.parse(enhance, d, ctx);
                    String wrap = sc.descriptionLine();
                    out.add(wrap.isBlank() ? dc : LoreParser.parse(enhance, wrap, ctx, Placeholder.component("desc", dc)));
                }
            }
        } else {
            EnhanceConfig.LoreCfg.Stats sc = cfg.stats();
            String tpl = ctx.locked() ? first(spec.lockedLine(), sc.lockedLine()) : first(spec.line(), sc.line());
            if (!tpl.isBlank()) out.add(LoreParser.parse(enhance, tpl, ctx));
        }
        return out;
    }

    private static String first(String a, String b) { return a != null ? a : (b != null ? b : ""); }
}
