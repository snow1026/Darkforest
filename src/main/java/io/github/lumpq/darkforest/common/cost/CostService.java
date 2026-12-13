package io.github.lumpq.darkforest.common.cost;

import io.github.lumpq.darkforest.common.Common;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

import java.util.ArrayList;
import java.util.List;

/** 비용 확인 / 차감 / 환급 / 표시 (강화와 랜덤 인챈트 공용) */
public final class CostService {
    private CostService() {}

    public static List<CostSpec> missing(List<CostSpec> costs, CostContext ctx) {
        List<CostSpec> out = new ArrayList<>();
        for (CostSpec c : costs) {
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
    public static boolean chargeAll(List<CostSpec> costs, CostContext ctx) {
        List<CostSpec> taken = new ArrayList<>();
        for (CostSpec c : costs) {
            boolean ok;
            try {
                ok = c.entry().take(ctx);
            } catch (RuntimeException e) {
                ok = false;
            }
            if (!ok) {
                for (CostSpec t : taken) t.entry().refund(ctx, 100);
                return true;
            }
            taken.add(c);
        }
        return false;
    }

    public static void refund(List<CostSpec> costs, CostContext ctx, double percent) {
        if (percent <= 0) return;
        for (CostSpec c : costs) c.entry().refund(ctx, Math.min(100, percent));
    }

    /** "강화석 3개, 경험치 5레벨" 형태의 한 줄 */
    public static Component describe(List<CostSpec> specs) {
        List<Component> parts = new ArrayList<>();
        for (CostSpec c : specs) {
            parts.add(Common.mm("<name> <amount><unit>",
                    Placeholder.parsed("name", c.name()),
                    Placeholder.unparsed("amount", c.entry().amountText()),
                    Placeholder.parsed("unit", c.unit())));
        }
        return Component.join(JoinConfiguration.separator(Component.text(", ")), parts);
    }

    /** GUI lore 의 <costs> 자리에 들어갈 줄들 */
    public static List<Component> lines(List<CostSpec> costs, CostContext ctx, CostLines cfg) {
        List<Component> out = new ArrayList<>();
        if (costs.isEmpty()) {
            if (!cfg.free().isEmpty()) out.add(Common.mm(cfg.free()));
            return out;
        }
        if (!cfg.header().isEmpty()) out.add(Common.mm(cfg.header()));
        for (CostSpec c : costs) {
            boolean ok;
            String have;
            try {
                ok = c.entry().has(ctx);
                have = c.entry().haveText(ctx);
            } catch (RuntimeException e) {
                ok = false;
                have = "?";
            }
            out.add(Common.mm(cfg.format(),
                    Placeholder.parsed("name", c.name()),
                    Placeholder.unparsed("amount", c.entry().amountText()),
                    Placeholder.parsed("unit", c.unit()),
                    Placeholder.unparsed("have", have),
                    Placeholder.parsed("status", ok ? cfg.statusOk() : cfg.statusNo()),
                    Placeholder.unparsed("type", c.entry().type())));
        }
        return out;
    }
}
