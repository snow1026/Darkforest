package io.github.lumpq.darkforest.common.cost;

import io.github.lumpq.darkforest.adapter.PaperAdapters;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/**
 * type: item
 * item: <costs.yml items 의 id>   또는   material / custom-model-data / item-model / name / pdc ... 를 직접 적음
 * amount: 개수
 * 강화 중인 아이템 자신은 비용으로 소모되지 않고, 장착 중인 장비와 보조 손은 제외됩니다.
 */
public record ItemCostType(Plugin owner) implements CostType {

    @Override
    public String id() {
        return "item";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CostItems items) {
        CostItems.Def def;
        if (e.contains("item")) {
            String id = e.getString("item", "");
            def = items.get(id);
            if (def == null) throw new IllegalArgumentException("정의되지 않은 커스텀 아이템: " + id);
        } else {
            def = CustomItems.parseDef("inline", e);
        }
        return new Entry(def, Math.max(1, e.getInt("amount", 1)));
    }

    private record Entry(CostItems.Def def, int amount) implements CostEntry {
        @Override
        public String type() {
            return "item";
        }

        @Override
        public String displayName() {
            return def.name() != null ? def.name() : "<lang:item."
                    + PaperAdapters.current().registry().materialKey(def.material())
                    .toString().replace(':', '.') + ">";
        }

        @Override
        public String amountText() {
            return String.valueOf(amount);
        }

        @Override
        public String unitText() {
            return "개";
        }

        @Override
        public boolean has(CostContext c) {
            return CustomItems.count(c.player(), def, c.targetSlot()) >= amount;
        }

        @Override
        public String haveText(CostContext c) {
            return String.valueOf(CustomItems.count(c.player(), def, c.targetSlot()));
        }

        @Override
        public boolean take(CostContext c) {
            return CustomItems.count(c.player(), def, c.targetSlot()) >= amount
                    && CustomItems.take(c.player(), def, amount, c.targetSlot());
        }

        @Override
        public void refund(CostContext c, double percent) {
            int n = (int) Math.floor(amount * percent / 100.0);
            if (n > 0) CustomItems.give(c.player(), def, n);
        }
    }
}
