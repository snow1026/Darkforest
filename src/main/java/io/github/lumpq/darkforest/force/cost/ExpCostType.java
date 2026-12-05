package io.github.lumpq.darkforest.force.cost;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** type: exp-level(경험치 레벨) 또는 exp-points(경험치 포인트), amount: 필요량 */
public final class ExpCostType implements ForceCostType {
    public enum Unit { LEVEL, POINTS }

    private final Plugin owner;
    private final Unit unit;

    public ExpCostType(Plugin owner, Unit unit) {
        this.owner = owner;
        this.unit = unit;
    }

    @Override public String id() { return unit == Unit.LEVEL ? "exp-level" : "exp-points"; }
    @Override public Plugin owner() { return owner; }

    @Override
    public CostEntry parse(ConfigurationSection e, CustomItems items) {
        return new Entry(unit, Math.max(1, e.getInt("amount", 1)));
    }

    private record Entry(Unit unit, int amount) implements CostEntry {
        @Override public String type() { return unit == Unit.LEVEL ? "exp-level" : "exp-points"; }
        @Override public String displayName() { return unit == Unit.LEVEL ? "경험치" : "경험치 포인트"; }
        @Override public String amountText() { return String.valueOf(amount); }
        @Override public String unitText() { return unit == Unit.LEVEL ? "레벨" : "pt"; }

        private int have(Player p) {
            return unit == Unit.LEVEL ? p.getLevel() : p.calculateTotalExperiencePoints();
        }

        @Override public boolean has(CostContext c) { return have(c.player()) >= amount; }
        @Override public String haveText(CostContext c) { return String.valueOf(have(c.player())); }

        @Override
        public boolean take(CostContext c) {
            Player p = c.player();
            if (have(p) < amount) return false;
            if (unit == Unit.LEVEL) p.giveExpLevels(-amount);
            else p.setExperienceLevelAndProgress(p.calculateTotalExperiencePoints() - amount);
            return true;
        }

        @Override
        public void refund(CostContext c, double percent) {
            int n = (int) Math.floor(amount * percent / 100.0);
            if (n <= 0) return;
            if (unit == Unit.LEVEL) c.player().giveExpLevels(n);
            else c.player().giveExp(n);
        }
    }
}
