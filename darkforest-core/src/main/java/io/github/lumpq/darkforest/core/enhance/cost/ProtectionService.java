package io.github.lumpq.darkforest.core.enhance.cost;

import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.enhance.EnhanceChance;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 보호 아이템 처리 (강화 전용). 일반 비용 처리는 core.cost.CostService 를 사용합니다. */
public final class ProtectionService {
    private ProtectionService() {}

    /** 위험한 결과(resultKey: destroy/down)를 막아줄 수 있고 보유 중인 첫 번째 보호 아이템. 없으면 null */
    public static CostConfig.Protection availableProtection(EnhanceEngine enhance, EnhanceConfig.Rule rule, int target, String resultKey, CostContext ctx) {
        for (CostConfig.Protection pr : enhance.costs().protectionsFor(rule, target)) {
            if (!pr.protects().contains(resultKey)) continue;
            if (enhance.costs().items().count(ctx.player(), pr.item(), ctx.targetSlot()) >= pr.amount()) return pr;
        }
        return null;
    }

    public static boolean consumeProtection(EnhanceEngine enhance, CostConfig.Protection pr, CostContext ctx) {
        return enhance.costs().items().take(ctx.player(), pr.item(), pr.amount(), ctx.targetSlot());
    }

    /** 강화 창 lore 의 <protections> 자리: 이번 시도에서 실제로 위험(파괴/하락 확률 > 0)한 경우에만 표시 */
    public static List<Component> protectionLines(EnhanceEngine enhance, EnhanceConfig.Rule rule, int target, EnhanceChance chance,
                                                  CostContext ctx) {
        CostConfig cc = enhance.costs();
        String format = cc.lines().protection();
        List<Component> out = new ArrayList<>();
        if (format.isBlank()) return out;
        for (CostConfig.Protection pr : cc.protectionsFor(rule, target)) {
            boolean relevant = (pr.protects().contains("destroy") && chance.destroy() > 0)
                    || (pr.protects().contains("down") && chance.down() > 0);
            if (!relevant) continue;
            int have = cc.items().count(ctx.player(), pr.item(), ctx.targetSlot());
            String protects = pr.protects().stream()
                    .map(k -> cc.lines().protectNames().getOrDefault(k, k))
                    .sorted().collect(Collectors.joining("/"));
            out.add(Common.mm(format,
                    Placeholder.parsed("name", pr.name()),
                    Placeholder.unparsed("amount", String.valueOf(pr.amount())),
                    Placeholder.unparsed("have", String.valueOf(have)),
                    Placeholder.unparsed("protects", protects)));
        }
        return out;
    }
}
