package io.github.lumpq.darkforest.force.cost;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

import java.util.Locale;

/**
 * type: health, amount: 소모할 체력(2 = 하트 1칸). 지불 후에도 살아 있어야 하므로 현재 체력이 amount 보다 커야 함
 */
public record HealthCostType(Plugin owner) implements ForceCostType {

    @Override
    public String id() {
        return "health";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CustomItems items) {
        double amount = e.getDouble("amount", 1);
        if (amount <= 0) throw new IllegalArgumentException("amount 는 0보다 커야 합니다.");
        return new Entry(amount);
    }

    private record Entry(double amount) implements CostEntry {
        @Override
        public String type() {
            return "health";
        }

        @Override
        public String displayName() {
            return "체력";
        }

        @Override
        public String amountText() {
            return trim(amount);
        }

        @Override
        public boolean has(CostContext c) {
            return c.player().getHealth() > amount;
        }

        @Override
        public String haveText(CostContext c) {
            return trim(c.player().getHealth());
        }

        @Override
        public boolean take(CostContext c) {
            if (c.player().getHealth() <= amount) return false;
            c.player().setHealth(c.player().getHealth() - amount);
            return true;
        }

        private static String trim(double d) {
            return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d);
        }
    }
}
