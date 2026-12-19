package io.github.lumpq.darkforest.enhance.skill;

import io.github.lumpq.darkforest.enhance.api.Active;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.Iterator;
import java.util.Map;

/** 자동 줍기: 블록 드롭이 바로 인벤토리로 들어감 (가득 차면 남은 만큼만 바닥에 드롭). double-drop 이후에 처리됨 */
public final class AutoPickupSkill extends EnhanceSkill implements Listener {
    public AutoPickupSkill(Plugin plugin) { super(plugin, "auto-pickup"); }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(BlockDropItemEvent e) {
        Player p = e.getPlayer();
        Active a = mainHand(p);
        if (a == null) return;

        Iterator<Item> it = e.getItems().iterator();
        while (it.hasNext()) {
            Item item = it.next();
            Map<Integer, ItemStack> left = p.getInventory().addItem(item.getItemStack());
            if (left.isEmpty()) it.remove();
            else item.setItemStack(left.values().iterator().next());
        }
    }
}
