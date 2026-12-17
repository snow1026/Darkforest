package io.github.lumpq.darkforest.force.lore;

import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.api.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 강화 정보 lore 블록(레벨 줄 + 능력치 + 특수 능력)을 만듭니다. */
public final class LoreRenderer {

    /** 외부 플러그인이 만드는 lore 섹션. force.yml 의 lore.layout 에 이름을 적으면 표시됨 */
    @FunctionalInterface
    public interface Section {
        List<Component> render(ForceConfig.Rule rule, int level, ItemStack item);
    }

    private record Reg(Plugin owner, Section section) {}

    private static final Map<String, Reg> SECTIONS = new ConcurrentHashMap<>();

    private LoreRenderer() {}

    public static void registerSection(Plugin owner, String name, Section section) {
        SECTIONS.put(name.toLowerCase(Locale.ROOT), new Reg(owner, section));
    }

    public static void unregisterAll(Plugin owner) {
        SECTIONS.values().removeIf(r -> r.owner() == owner);
    }

    // ------------------------------------------------------------ 블록 생성
    public static List<Component> build(ForceConfig.Rule rule, int level, ItemStack item) {
        ForceConfig.LoreCfg cfg = Force.config().lore();
        List<List<Component>> sections = new ArrayList<>();

        for (String name : cfg.layout()) {
            String n = name.toLowerCase(Locale.ROOT);
            List<Component> lines;
            switch (n) {
                case "level" -> lines = List.of(Force.levelLine(level, rule.maxLevel()));
                case "stats" -> lines = cfg.enabled() ? statLines(rule, level, item, cfg) : List.of();
                case "skills" -> lines = cfg.enabled() ? skillLines(rule, level, item, cfg) : List.of();
                default -> {
                    Reg reg = SECTIONS.get(n);
                    lines = reg == null ? List.of() : reg.section().render(rule, level, item);
                }
            }
            if (lines != null && !lines.isEmpty()) sections.add(lines);
        }

        List<Component> out = new ArrayList<>();
        for (int i = 0; i < sections.size(); i++) {
            if (i > 0 && !cfg.separator().isEmpty()) out.add(Force.mm(cfg.separator()));
            out.addAll(sections.get(i));
        }
        return out;
    }

    private static List<Component> statLines(ForceConfig.Rule rule, int level, ItemStack item, ForceConfig.LoreCfg cfg) {
        ForceConfig.LoreCfg.Stats sc = cfg.stats();
        if (!sc.enabled()) return List.of();
        if (sc.vanilla().enabled()) return vanillaStatLines(rule, level, item, sc);
        List<Component> out = new ArrayList<>();
        for (ForceStat stat : orderedStats(sc.order())) {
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
    private static List<Component> vanillaStatLines(ForceConfig.Rule rule, int level, ItemStack item,
                                                    ForceConfig.LoreCfg.Stats sc) {
        List<Component> out = new ArrayList<>(VanillaRenderer.render(rule, level, item));
        for (ForceStat stat : orderedStats(sc.order())) {
            LoreContext ctx = context(stat, rule, level, item);
            if (ctx == null || ctx.locked() || !ctx.spec().shown()) continue;
            if (!stat.vanillaMods(ctx.active()).isEmpty()) {
                if (VanillaRenderer.isBonusDamage(rule, stat) && Math.abs(ctx.rawValue()) >= 1e-9) {
                    out.add(LoreParser.parse(sc.vanilla().bonusLine(), ctx));
                }
                continue;
            }
            if (!sc.vanilla().extraLines()) continue;
            if (!sc.showZero() && Math.abs(ctx.rawValue()) < 1e-9) continue;
            out.addAll(stat.loreLines(ctx));
        }
        return out;
    }

    private static List<Component> skillLines(ForceConfig.Rule rule, int level, ItemStack item, ForceConfig.LoreCfg cfg) {
        ForceConfig.LoreCfg.Skills sc = cfg.skills();
        if (!sc.enabled()) return List.of();
        List<Component> out = new ArrayList<>();
        for (ForceSkill skill : orderedSkills(sc.order())) {
            LoreContext ctx = context(skill, rule, level, item);
            if (ctx == null || !ctx.spec().shown()) continue;
            if (ctx.locked() && !sc.showLocked()) continue;
            out.addAll(skill.loreLines(ctx));
        }
        if (!out.isEmpty() && !sc.header().isEmpty()) out.addFirst(header(sc.header(), rule, level));
        return out;
    }

    private static Component header(String template, ForceConfig.Rule rule, int level) {
        return Force.mm(template, Placeholder.unparsed("level", String.valueOf(level)),
                Placeholder.unparsed("max", String.valueOf(rule.maxLevel())));
    }

    private static LoreContext context(ForceEffect effect, ForceConfig.Rule rule, int level, ItemStack item) {
        if (!effect.enabled()) return null;
        Binding b = effect.bindingFor(rule.name());
        if (b == null || !b.enabled()) return null;
        return new LoreContext(rule, level, rule.maxLevel(), item, effect, b, effect.active(rule, level));
    }

    private static List<ForceStat> orderedStats(List<String> order) {
        List<ForceStat> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            ForceStat s = ForceApiEngine.stat(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (ForceStat s : ForceApiEngine.stats()) if (seen.add(s.id())) out.add(s);
        return out;
    }

    private static List<ForceSkill> orderedSkills(List<String> order) {
        List<ForceSkill> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String id : order) {
            ForceSkill s = ForceApiEngine.skill(id);
            if (s != null && seen.add(id)) out.add(s);
        }
        for (ForceSkill s : ForceApiEngine.skills()) if (seen.add(s.id())) out.add(s);
        return out;
    }

    // ------------------------------------------------------------ 기본 줄 형식 (ForceEffect#loreLines 의 기본 구현)
    public static List<Component> defaultLines(ForceEffect effect, LoreContext ctx) {
        ForceConfig.LoreCfg cfg = Force.config().lore();
        LoreSpec spec = ctx.spec();
        List<Component> out = new ArrayList<>();

        if (effect instanceof ForceSkill) {
            ForceConfig.LoreCfg.Skills sc = cfg.skills();
            String tpl = ctx.locked() ? first(spec.lockedLine(), sc.lockedLine()) : first(spec.line(), sc.line());
            if (!tpl.isBlank()) out.add(LoreParser.parse(tpl, ctx));
            boolean desc = ctx.locked() ? sc.lockedShowDescription() : sc.showDescription();
            if (desc) {
                for (String d : spec.descriptionOrEmpty()) {
                    Component dc = LoreParser.parse(d, ctx);
                    String wrap = sc.descriptionLine();
                    out.add(wrap.isBlank() ? dc : LoreParser.parse(wrap, ctx, Placeholder.component("desc", dc)));
                }
            }
        } else {
            ForceConfig.LoreCfg.Stats sc = cfg.stats();
            String tpl = ctx.locked() ? first(spec.lockedLine(), sc.lockedLine()) : first(spec.line(), sc.line());
            if (!tpl.isBlank()) out.add(LoreParser.parse(tpl, ctx));
        }
        return out;
    }

    private static String first(String a, String b) { return a != null ? a : (b != null ? b : ""); }
}
