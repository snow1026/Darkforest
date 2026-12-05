package io.github.lumpq.darkforest.force.skill;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceSkill;
import io.github.lumpq.darkforest.force.api.Globs;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/** 드롭 배수: blocks(와일드카드)에 해당하는 블록을 캘 때 chance % 확률로 드롭이 multiplier 배 */
public final class DoubleDropSkill extends ForceSkill implements Listener {
    private record Settings(List<Pattern> blocks, double chance, int multiplier) {}

    public DoubleDropSkill(Plugin plugin) { super(plugin, "double-drop"); }

    @Override
    protected Object parseSettings(ConfigurationSection e) {
        List<Pattern> blocks = e.getStringList("blocks").stream().map(Globs::compile).toList();
        return new Settings(blocks, e.getDouble("chance", 100), Math.max(1, e.getInt("multiplier", 2)));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Active a = mainHand(e.getPlayer());
        if (a == null) return;
        Settings s = a.settings(Settings.class);
        if (!s.blocks().isEmpty() && !Globs.matches(s.blocks(), e.getBlockState().getType().name())) return;
        if (ThreadLocalRandom.current().nextDouble() * 100.0 >= s.chance()) return;

        for (Item item : e.getItems()) {
            ItemStack stack = item.getItemStack();
            stack.setAmount(Math.min(stack.getMaxStackSize(), stack.getAmount() * s.multiplier()));
            item.setItemStack(stack);
        }
    }
}
