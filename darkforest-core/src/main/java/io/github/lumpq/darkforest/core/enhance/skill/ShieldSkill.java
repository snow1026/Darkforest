package io.github.lumpq.darkforest.core.enhance.skill;

import io.github.lumpq.darkforest.enhance.Active;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.Objects;

/**
 * 방패로 막으면 상대 방패를 처리. action: DELETE(삭제) | BREAK(삭제 + 파괴 효과음) | DISABLE(cooldown-ticks 동안 사용 불가)
 * 막았는지는 "방패를 들고 있고 공격이 정면에서 왔는지"로 판단합니다.
 */
public final class ShieldSkill extends BaseSkill implements Listener {
    public enum Action { DELETE, BREAK, DISABLE }

    private record Settings(Action action, int cooldown) {}

    private final Action defaultAction;

    public ShieldSkill(Plugin plugin, String id, Action defaultAction) {
        super(plugin, id);
        this.defaultAction = defaultAction;
    }

    @Override
    public Object parseSettings(ConfigurationSection e) {
        Action action;
        try {
            action = Action.valueOf(e.getString("action", defaultAction.name()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            action = defaultAction;
        }
        return new Settings(action, e.getInt("cooldown-ticks", 100));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim) || !victim.isBlocking()) return;
        Active a = attackerActive(e.getDamager());
        if (a == null || !facing(victim, e.getDamager())) return;

        EquipmentSlot hand = victim.getInventory().getItemInMainHand().getType() == Material.SHIELD
                ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        ItemStack shield = victim.getInventory().getItem(hand);
        if (Objects.requireNonNull(shield).getType() != Material.SHIELD) return;

        Settings s = a.settings(Settings.class);
        switch (s.action()) {
            case DELETE -> victim.getInventory().setItem(hand, null);
            case BREAK -> {
                victim.getInventory().setItem(hand, null);
                victim.getWorld().playSound(victim.getLocation(), "item.shield.break", SoundCategory.PLAYERS, 1f, 1f);
            }
            case DISABLE -> {
                victim.setCooldown(Material.SHIELD, s.cooldown());
                try {
                    victim.getClass().getMethod("clearActiveItem").invoke(victim);
                } catch (ReflectiveOperationException ignored) { }
            }
        }
    }

    private static boolean facing(Player victim, Entity source) {
        Vector view = victim.getLocation().getDirection().setY(0);
        Vector to = source.getLocation().toVector().subtract(victim.getLocation().toVector()).setY(0);
        if (view.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return true;
        return view.normalize().dot(to.normalize()) > 0;
    }
}
