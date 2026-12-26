package io.github.lumpq.darkforest.core.common.gui;

import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.snowlib.gui.GuiSession;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/** 모든 창의 버튼 소리. 창마다 따로 적지 않아도 되도록 한곳에서 냄. 소리는 config.yml 의 feedback.sounds.click */
public final class ClickSounds implements Listener {
    /** 버튼 소리를 스스로 내는 창의 ID */
    public static final String OWN = "darkforest-own-click";

    private final JavaPlugin plugin;

    public ClickSounds(JavaPlugin plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR) // 창의 클릭은 아이템이 움직이지 않도록 늘 취소됨
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiSession session) || session.gui().plugin() != plugin || OWN.equals(session.gui().id())) return;
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize() || !(event.getWhoClicked() instanceof Player player) || !button(event.getCurrentItem())) return;
        Feedback.play(player, Feedback.parseSound(plugin.getConfig().getConfigurationSection("feedback.sounds.click"), plugin.getLogger(), "config.yml", "click"));
    }

    /** 이름이 없는 채움 아이템은 버튼이 아님 */
    @SuppressWarnings("deprecation") // Spigot에서도 되는 방법
    private static boolean button(ItemStack item) {
        if (ItemUtil.isEmpty(item)) return false;
        return !item.hasItemMeta() || !item.getItemMeta().isHideTooltip() && !(item.getItemMeta().hasDisplayName() && item.getItemMeta().getDisplayName().isBlank());
    }
}
