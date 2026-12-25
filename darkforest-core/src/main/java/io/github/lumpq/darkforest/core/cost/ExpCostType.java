package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostContext;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.cost.CostItems;
import io.github.lumpq.darkforest.cost.CostType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** type: exp-level(경험치 레벨) 또는 exp-points(경험치 포인트), amount: 필요량 */
public final class ExpCostType implements CostType {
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
    public CostEntry parse(ConfigurationSection e, CostItems items) {
        return new Entry(unit, Math.max(1, e.getInt("amount", 1)));
    }

    private record Entry(Unit unit, int amount) implements CostEntry {
        @Override public String type() { return unit == Unit.LEVEL ? "exp-level" : "exp-points"; }
        @Override public String displayName() { return unit == Unit.LEVEL ? "경험치" : "경험치 포인트"; }
        @Override public String amountText() { return String.valueOf(amount); }
        @Override public String unitText() { return unit == Unit.LEVEL ? "레벨" : "pt"; }

        private int have(Player p) {
            return unit == Unit.LEVEL ? p.getLevel() : totalExperience(p);
        }

        @Override public boolean has(CostContext c) { return have(c.player()) >= amount; }
        @Override public String haveText(CostContext c) { return String.valueOf(have(c.player())); }

        @Override
        public boolean take(CostContext c) {
            Player p = c.player();
            if (have(p) < amount) return false;
            if (unit == Unit.LEVEL) p.giveExpLevels(-amount);
            else setExperience(p, totalExperience(p) - amount);
            return true;
        }

        private static int totalExperience(Player player) {
            int level = player.getLevel();
            int total = level <= 16 ? level * level + 6 * level
                    : level <= 31 ? (int) (2.5 * level * level - 40.5 * level + 360)
                    : (int) (4.5 * level * level - 162.5 * level + 2220);
            int toNext = level <= 15 ? 2 * level + 7 : level <= 30 ? 5 * level - 38 : 9 * level - 158;
            return total + Math.round(player.getExp() * toNext);
        }

        private static void setExperience(Player player, int points) {
            int left = Math.max(0, points);
            int level = 0;
            while (left >= (level <= 15 ? 2 * level + 7 : level <= 30 ? 5 * level - 38 : 9 * level - 158)) {
                int next = level <= 15 ? 2 * level + 7 : level <= 30 ? 5 * level - 38 : 9 * level - 158;
                left -= next;
                level++;
            }
            int toNext = level <= 15 ? 2 * level + 7 : level <= 30 ? 5 * level - 38 : 9 * level - 158;
            player.setLevel(level);
            player.setExp((float) left / toNext);
            player.setTotalExperience(Math.max(0, points));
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
