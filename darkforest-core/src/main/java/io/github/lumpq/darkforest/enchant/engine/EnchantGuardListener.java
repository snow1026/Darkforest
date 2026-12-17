package io.github.lumpq.darkforest.enchant.engine;

import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

/** 고정된 인챈트를 숫돌로 지우지 못하게 막습니다. (enchant.yml lock.block-grindstone) */
public final class EnchantGuardListener implements Listener {

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGrindstone(InventoryClickEvent e) {
        if (!EnchantApiEngine.isActive() || !Enchant.config().lock().blockGrindstone()) return;
        if (e.getView().getTopInventory().getType() != InventoryType.GRINDSTONE) return;
        if (e.getSlotType() != InventoryType.SlotType.RESULT) return;
        for (int i = 0; i < 2; i++) {
            ItemStack in = e.getView().getTopInventory().getItem(i);
            if (in == null || in.getType().isAir()) continue;
            if (!Enchant.state(in).locks().isEmpty()) {
                e.setCancelled(true);
                if (e.getWhoClicked() instanceof Player p) {
                    Enchant.send(p, "grindstone-blocked", Enchant.placeholders(p, in, Enchant.state(in)), 0);
                }
                return;
            }
        }
    }
}
