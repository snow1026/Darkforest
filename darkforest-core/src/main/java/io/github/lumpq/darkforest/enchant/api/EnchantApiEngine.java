package io.github.lumpq.darkforest.enchant.api;

import io.github.lumpq.darkforest.common.cost.CostRegistry;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enchant.Enchant;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 다크포레스트 랜덤 인챈트 API.
 * 이벤트: api.event.EnchantRollEvent / EnchantRolledEvent / EnchantLockEvent / EnchantLockedEvent
 * 비용 종류는 강화(EnhanceApi.registerCostType)와 같은 등록소를 사용합니다.
 * (plugin.yml 에 depend: [Darkforest] 필요)
 */
@SuppressWarnings("unused")
public final class EnchantApiEngine {
    private static Plugin plugin;
    private static volatile boolean active = true;

    private EnchantApiEngine() {}

    public static void init(Plugin p) {
        plugin = p;
        refreshActive();
    }

    /** false 면 랜덤 인챈트 창이 열리지 않고 바닐라 인챈트 테이블이 동작합니다. (config.yml enchant.enabled) */
    public static boolean isActive() { return active; }

    public static void refreshActive() { active = plugin.getConfig().getBoolean("enchant.enabled", true); }

    // ------------------------------------------------------------ 조회
    public static boolean isEnchantable(ItemStack item) { return Enchant.isEnchantable(item); }

    /** 현재 인챈트 슬롯 수 (한 번도 굴리지 않았으면 초기값) */
    public static int capacity(ItemStack item) { return Enchant.state(item).capacity(); }

    /** 설정의 최대 슬롯 수 */
    public static int maxCapacity() { return Enchant.config().count().max(); }

    /** 슬롯을 직접 설정 (1 ~ 최대 슬롯) */
    public static void setCapacity(ItemStack item, int capacity) { Enchant.setCapacity(item, capacity); }

    /** 이 아이템을 굴린 횟수 */
    public static int rolls(ItemStack item) { return Enchant.state(item).rolls(); }

    /** 슬롯이 다음에 늘어날 확률(%) */
    public static double growthChance(ItemStack item) { return Enchant.growthChance(item, Enchant.state(item)); }

    public static List<Enchant.Lock> locks(ItemStack item) { return new ArrayList<>(Enchant.state(item).locks().values()); }

    public static boolean isLocked(ItemStack item, Enchantment e) {
        return Enchant.state(item).locks().containsKey(Enchant.keyOf(e));
    }

    // ------------------------------------------------------------ 조작 (비용 처리 없음)
    /** 인챈트를 굴림. 아이템을 직접 수정합니다. */
    public static Enchant.RollResult roll(ItemStack item) { return Enchant.roll(item); }

    /** 붙어 있는 인챈트를 고정. 붙어 있지 않으면 false */
    public static boolean lock(ItemStack item, Enchantment e, boolean permanent) { return Enchant.lock(item, e, permanent); }

    public static boolean unlock(ItemStack item, Enchantment e) { return Enchant.unlock(item, e); }

    /** 아이템의 랜덤 인챈트 정보(인챈트, 슬롯, 고정, lore)를 모두 지움 */
    public static void clear(ItemStack item) { Enchant.clear(item); }

    public static void refreshLore(ItemStack item) { Enchant.refreshLore(item); }

    // ------------------------------------------------------------ 비용 종류
    /** enchant.yml 과 costs.yml 에서 type 으로 쓸 수 있는 비용 종류를 등록 */
    public static void registerCostType(CostType type) { CostRegistry.register(type); }

    public static void unregisterCostType(String id) { CostRegistry.unregister(id); }

    public static Collection<CostType> costTypes() { return CostRegistry.all(); }
}
