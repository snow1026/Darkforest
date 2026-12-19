package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.common.Patterns;
import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.Material;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/** 드롭 배수: blocks(와일드카드)에 해당하는 블록을 캘 때 chance % 확률로 드롭이 multiplier 배 */
public final class DoubleDropSkill extends EnhanceSkill implements Listener {
    private record Settings(List<Pattern> blocks, double chance, int multiplier) {}

    public DoubleDropSkill(Plugin plugin) { super(plugin, "double-drop"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) {
        List<Pattern> blocks = e.getStringList("blocks").stream().map(Patterns::glob).toList();
        return new Settings(blocks, e.getDouble("chance", 100), Math.max(1, e.getInt("multiplier", 2)));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Active a = mainHand(e.getPlayer());
        if (a == null) return;
        Settings s = a.settings(Settings.class);

        Material block = e.getBlockState().getType();
        if (!s.blocks().isEmpty() && !Patterns.any(s.blocks(), block.name())) return;

        // 상자 등 보관 블록은 내용물까지 복사되므로 제외
        if (e.getBlockState() instanceof InventoryHolder) return;

        // 덜 자란 작물 제외
        boolean crop = switch (block) {
            case WHEAT, CARROTS, POTATOES, BEETROOTS, NETHER_WART, COCOA -> true;
            default -> false;
        };
        if (crop && e.getBlockState().getBlockData() instanceof Ageable age && age.getAge() < age.getMaximumAge()) return;

        if (ThreadLocalRandom.current().nextDouble() * 100.0 >= s.chance()) return;

        for (Item item : e.getItems()) {
            ItemStack stack = item.getItemStack();
            // 블록 자체가 드롭되면 다시 설치해 불릴 수 있으므로 제외
            // (네더 와트는 다 자란 작물도 블록과 아이템 타입이 같아서 예외)
            if (stack.getType() == block && block != Material.NETHER_WART) continue;

            stack.setAmount(Math.min(stack.getMaxStackSize(), stack.getAmount() * s.multiplier()));
            item.setItemStack(stack);
        }
    }
}
