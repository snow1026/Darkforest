package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.darkforest.cost.CostType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/**
 * type: food, amount: 소모할 허기(배고픔 한 칸 = 2). 현재 허기가 amount 이상이어야 함
 */
public record FoodCostType(Plugin owner) implements CostType {

    @Override
    public String id() {
        return "food";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CostItems items) {
        return new Entry(Math.max(1, e.getInt("amount", 1)));
    }

    private record Entry(int amount) implements CostEntry {
        @Override
        public String type() {
            return "food";
        }

        @Override
        public String displayName() {
            return "허기";
        }

        @Override
        public String amountText() {
            return String.valueOf(amount);
        }

        @Override
        public boolean has(CostContext c) {
            return c.player().getFoodLevel() >= amount;
        }

        @Override
        public String haveText(CostContext c) {
            return String.valueOf(c.player().getFoodLevel());
        }

        @Override
        public boolean take(CostContext c) {
            if (c.player().getFoodLevel() < amount) return false;
            c.player().setFoodLevel(c.player().getFoodLevel() - amount);
            return true;
        }

        @Override
        public void refund(CostContext c, double percent) {
            int n = (int) Math.floor(amount * percent / 100.0);
            if (n > 0) c.player().setFoodLevel(Math.min(20, c.player().getFoodLevel() + n));
        }
    }
}
