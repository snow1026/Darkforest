package io.github.lumpq.darkforest.force.cost;

import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 비용 확인 / 차감 / 환급 / 표시, 그리고 보호 아이템 처리 */
public final class CostService {
    private CostService() {}

    public static List<CostConfig.CostSpec> missing(List<CostConfig.CostSpec> costs, CostContext ctx) {
        List<CostConfig.CostSpec> out = new ArrayList<>();
        for (CostConfig.CostSpec c : costs) {
            boolean ok;
            try {
                ok = c.entry().has(ctx);
            } catch (RuntimeException e) {
                ok = false;
            }
            if (!ok) out.add(c);
        }
        return out;
    }

    /** 전부 차감하거나 아무것도 차감하지 않음 (중간에 실패하면 이미 차감한 것을 되돌림) */
    public static boolean charge(List<CostConfig.CostSpec> costs, CostContext ctx) {
        List<CostConfig.CostSpec> taken = new ArrayList<>();
        for (CostConfig.CostSpec c : costs) {
            boolean ok;
            try {
                ok = c.entry().take(ctx);
            } catch (RuntimeException e) {
                ok = false;
            }
            if (!ok) {
                for (CostConfig.CostSpec t : taken) t.entry().refund(ctx, 100);
                return false;
            }
            taken.add(c);
        }
        return true;
    }

    public static void refund(List<CostConfig.CostSpec> costs, CostContext ctx, double percent) {
        if (percent <= 0) return;
        for (CostConfig.CostSpec c : costs) c.entry().refund(ctx, Math.min(100, percent));
    }

    /** "강화석 3개, 경험치 5레벨" 형태의 한 줄 */
    public static Component describe(List<CostConfig.CostSpec> specs) {
        List<Component> parts = new ArrayList<>();
        for (CostConfig.CostSpec c : specs) {
            parts.add(Force.mm("<name> <amount><unit>",
                    Placeholder.parsed("name", c.name()),
                    Placeholder.unparsed("amount", c.entry().amountText()),
                    Placeholder.parsed("unit", c.unit())));
        }
        return Component.join(JoinConfiguration.separator(Component.text(", ")), parts);
    }

    /** 강화 창 lore 의 <costs> 자리에 들어갈 줄들 */
    public static List<Component> lines(List<CostConfig.CostSpec> costs, CostContext ctx) {
        CostConfig.Lines cfg = Force.costs().lines();
        List<Component> out = new ArrayList<>();
        if (costs.isEmpty()) {
            if (!cfg.free().isEmpty()) out.add(Force.mm(cfg.free()));
            return out;
        }
        if (!cfg.header().isEmpty()) out.add(Force.mm(cfg.header()));
        for (CostConfig.CostSpec c : costs) {
            boolean ok;
            String have;
            try {
                ok = c.entry().has(ctx);
                have = c.entry().haveText(ctx);
            } catch (RuntimeException e) {
                ok = false;
                have = "?";
            }
            out.add(Force.mm(cfg.format(),
                    Placeholder.parsed("name", c.name()),
                    Placeholder.unparsed("amount", c.entry().amountText()),
                    Placeholder.parsed("unit", c.unit()),
                    Placeholder.unparsed("have", have),
                    Placeholder.parsed("status", ok ? cfg.statusOk() : cfg.statusNo()),
                    Placeholder.unparsed("type", c.entry().type())));
        }
        return out;
    }

    // ------------------------------------------------------------ 보호 아이템
    /** 위험한 결과(resultKey: destroy/down)를 막아줄 수 있고 보유 중인 첫 번째 보호 아이템. 없으면 null */
    public static CostConfig.Protection availableProtection(ForceConfig.Rule rule, int target,
                                                            String resultKey, CostContext ctx) {
        for (CostConfig.Protection pr : Force.costs().protectionsFor(rule, target)) {
            if (!pr.protects().contains(resultKey)) continue;
            if (CustomItems.count(ctx.player(), pr.item(), ctx.targetSlot()) >= pr.amount()) return pr;
        }
        return null;
    }

    public static boolean consumeProtection(CostConfig.Protection pr, CostContext ctx) {
        return CustomItems.take(ctx.player(), pr.item(), pr.amount(), ctx.targetSlot());
    }

    /** 강화 창 lore 의 <protections> 자리: 이번 시도에서 실제로 위험(파괴/하락 확률 > 0)한 경우에만 표시 */
    public static List<Component> protectionLines(ForceConfig.Rule rule, int target, ForceConfig.Chance chance,
                                                  CostContext ctx) {
        CostConfig cc = Force.costs();
        String format = cc.lines().protection();
        List<Component> out = new ArrayList<>();
        if (format.isBlank()) return out;
        for (CostConfig.Protection pr : cc.protectionsFor(rule, target)) {
            boolean relevant = (pr.protects().contains("destroy") && chance.destroy() > 0)
                    || (pr.protects().contains("down") && chance.down() > 0);
            if (!relevant) continue;
            int have = CustomItems.count(ctx.player(), pr.item(), ctx.targetSlot());
            String protects = pr.protects().stream()
                    .map(k -> cc.lines().protectNames().getOrDefault(k, k))
                    .sorted().collect(Collectors.joining("/"));
            out.add(Force.mm(format,
                    Placeholder.parsed("name", pr.name()),
                    Placeholder.unparsed("amount", String.valueOf(pr.amount())),
                    Placeholder.unparsed("have", String.valueOf(have)),
                    Placeholder.unparsed("protects", protects)));
        }
        return out;
    }
}
