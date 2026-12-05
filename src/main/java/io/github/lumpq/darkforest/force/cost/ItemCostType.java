package io.github.lumpq.darkforest.force.cost;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;

import java.util.Map;

/**
 * type: item
 * item: <costs.yml items 의 id>   또는   material / custom-model-data / item-model / name / pdc ... 를 직접 적음
 * amount: 개수
 * 강화 중인 아이템 자신은 비용으로 소모되지 않고, 장착 중인 장비와 보조 손은 제외됩니다.
 */
public record ItemCostType(Plugin owner) implements ForceCostType {

    @Override
    public String id() {
        return "item";
    }

    @Override
    public CostEntry parse(ConfigurationSection e, CustomItems items) {
        CustomItems.Def def;
        if (e.contains("item")) {
            String id = e.getString("item", "");
            def = items.get(id);
            if (def == null) throw new IllegalArgumentException("정의되지 않은 커스텀 아이템: " + id);
        } else {
            def = CustomItems.parseDef("inline", e);
        }
        return new Entry(def, Math.max(1, e.getInt("amount", 1)));
    }

    private record Entry(CustomItems.Def def, int amount) implements CostEntry {
        @Override
        public String type() {
            return "item";
        }

        @Override
        public String displayName() {
            return def.name() != null ? def.name() : "<lang:" + def.material().translationKey() + ">";
        }

        @Override
        public String amountText() {
            return String.valueOf(amount);
        }

        @Override
        public String unitText() {
            return "개";
        }

        private int count(CostContext c) {
            int n = 0;
            ItemStack[] st = c.player().getInventory().getStorageContents();
            for (int i = 0; i < st.length; i++) {
                if (i == c.targetSlot()) continue;
                if (CustomItems.matches(def, st[i])) n += st[i].getAmount();
            }
            return n;
        }

        @Override
        public boolean has(CostContext c) {
            return count(c) >= amount;
        }

        @Override
        public String haveText(CostContext c) {
            return String.valueOf(count(c));
        }

        @Override
        public boolean take(CostContext c) {
            PlayerInventory inv = c.player().getInventory();
            int left = amount;
            for (int i = 0; i < 36 && left > 0; i++) {
                if (i == c.targetSlot()) continue;
                ItemStack s = inv.getItem(i);
                if (!CustomItems.matches(def, s)) continue;
                int t = Math.min(left, s.getAmount());
                if (t >= s.getAmount()) {
                    inv.setItem(i, null);
                } else {
                    s.setAmount(s.getAmount() - t);
                    inv.setItem(i, s);
                }
                left -= t;
            }
            return left == 0;
        }

        @Override
        public void refund(CostContext c, double percent) {
            int n = (int) Math.floor(amount * percent / 100.0);
            Player p = c.player();
            while (n > 0) {
                int give = Math.min(n, def.material().getMaxStackSize());
                Map<Integer, ItemStack> left = p.getInventory().addItem(CustomItems.create(def, give));
                Location loc = p.getLocation();
                for (ItemStack rest : left.values()) loc.getWorld().dropItemNaturally(loc, rest);
                n -= give;
            }
        }
    }
}
