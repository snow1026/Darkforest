package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.Map;

/** 다이아몬드와 에메랄드 같은 재료로 비용을 받습니다. 블록 하나는 9개로 셉니다. */
final class Payment {
    private static final Map<Material, Material> BLOCKS = Map.of(
            Material.DIAMOND, Material.DIAMOND_BLOCK, Material.EMERALD, Material.EMERALD_BLOCK,
            Material.IRON_INGOT, Material.IRON_BLOCK, Material.GOLD_INGOT, Material.GOLD_BLOCK,
            Material.NETHERITE_INGOT, Material.NETHERITE_BLOCK, Material.LAPIS_LAZULI, Material.LAPIS_BLOCK);

    private Payment() {}

    static int count(Player player, Material material, boolean blocks) {
        Material block = blocks ? BLOCKS.get(material) : null;
        int total = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (plain(item, material)) total += item.getAmount();
            else if (block != null && plain(item, block)) total += item.getAmount() * 9;
        }
        return total;
    }

    /** 낱개를 먼저 쓰고 모자라면 블록을 쓴 뒤 거스름돈을 돌려줌 */
    static boolean take(Player player, Material material, int amount, boolean blocks) {
        if (amount <= 0) return true;
        if (count(player, material, blocks) < amount) return false;
        int left = amount - remove(player, material, amount);
        if (left <= 0) return true;
        int broken = (left + 8) / 9;
        remove(player, BLOCKS.get(material), broken);
        give(player, material, broken * 9 - left);
        return true;
    }

    static void give(Player player, Material material, int amount) {
        for (int left = amount; left > 0; left -= material.getMaxStackSize()) {
            SnowItem.of(material).amount(Math.min(left, material.getMaxStackSize())).giveOrDrop(player);
        }
    }

    private static int remove(Player player, Material material, int amount) {
        PlayerInventory inventory = player.getInventory();
        int left = amount;
        for (int slot = 0; slot < 36 && left > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (!plain(item, material)) continue;
            int taken = Math.min(left, item.getAmount());
            left -= taken;
            if (taken == item.getAmount()) inventory.setItem(slot, null);
            else {
                item.setAmount(item.getAmount() - taken);
                inventory.setItem(slot, item);
            }
        }
        return amount - left;
    }

    /** 이름이나 효과가 붙은 아이템은 비용으로 쓰지 않음 */
    private static boolean plain(ItemStack item, Material material) {
        return !ItemUtil.isEmpty(item) && item.getType() == material && !item.hasItemMeta();
    }
}
