package io.github.lumpq.darkforest.core.enchant;

import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.enchant.EnchantApi;
import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import io.github.lumpq.darkforest.enchant.LockedEnchantment;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** 랜덤 인챈트 API 구현입니다. 아이템 처리는 {@link EnchantEngine}에 맡깁니다. */
public final class EnchantApiImpl implements EnchantApi {
    private final Plugin plugin;
    private final EnchantEngine engine;
    private volatile boolean active;
    private EnchantGui gui;

    public EnchantApiImpl(Plugin plugin, EnchantEngine engine) {
        this.plugin = plugin;
        this.engine = engine;
    }

    public void gui(EnchantGui value) { gui = value; }

    /** config.yml 의 enchant.enabled 를 다시 읽어 적용 */
    public void refreshActive() {
        active = engine.config() != null && plugin.getConfig().getBoolean("enchant.enabled", true);
    }

    @Override public boolean isActive() { return active; }
    @Override public boolean isEnchantable(ItemStack item) { return engine.isEnchantable(item); }
    @Override public int capacity(ItemStack item) { return engine.state(item).capacity(); }
    @Override public int maxCapacity() { return engine.config().count().max(); }
    @Override public void setCapacity(ItemStack item, int capacity) { engine.setCapacity(item, capacity); }
    @Override public int rolls(ItemStack item) { return engine.state(item).rolls(); }
    @Override public double growthChance(ItemStack item) { return engine.growthChance(item, engine.state(item)); }
    @Override public List<LockedEnchantment> locks(ItemStack item) { return List.copyOf(engine.state(item).locks().values()); }
    @Override public EnchantRollResult roll(ItemStack item) { return engine.roll(item); }
    @Override public void open(Player player) { gui.open(player); }
    @Override public boolean unlock(ItemStack item, Enchantment enchantment) { return engine.unlock(item, enchantment); }
    @Override public void clear(ItemStack item) { engine.clear(item); }
    @Override public void refreshLore(ItemStack item) { engine.refreshLore(item); }

    @Override
    public List<CostEntry> costs(ItemStack item) {
        return engine.costs().rollCosts(engine.vars(item, engine.state(item), 0)).stream().map(CostSpec::entry).toList();
    }

    @Override
    public boolean isLocked(ItemStack item, Enchantment enchantment) {
        return engine.state(item).locks().containsKey(engine.keyOf(enchantment));
    }

    @Override
    public boolean lock(ItemStack item, Enchantment enchantment, boolean permanent) {
        return engine.lock(item, enchantment, permanent);
    }
}
