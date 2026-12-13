package io.github.lumpq.darkforest.avatar;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

/** 접속/퇴장, 아바타 엔티티 보호와 클릭·공격 처리 */
public final class AvatarListener implements Listener {
    private final AvatarManager avatars;

    public AvatarListener(AvatarManager avatars) {
        this.avatars = avatars;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (avatars.isBroken(event.getUniqueId())) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Component.text(
                    "아바타 데이터가 손상되었습니다. 관리자에게 문의하세요.", NamedTextColor.RED));
        }
    }

    /** 다른 플러그인이 인벤토리를 읽기 전에 복구 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        avatars.restore(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuitFirst(PlayerQuitEvent event) {
        avatars.captureHealth(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        avatars.recordQuit(event.getPlayer());
    }

    // ------------------------------------------------------------ 우클릭
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        interact(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAt(PlayerInteractAtEntityEvent event) {
        interact(event);
    }

    private void interact(PlayerInteractEntityEvent event) {
        UUID owner = avatars.ownerOf(event.getRightClicked());
        if (owner == null) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND
                || event.getPlayer().getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        avatars.open(event.getPlayer(), owner);
    }

    // ------------------------------------------------------------ 공격 / 피해
    /** 히트박스를 때리면 아바타 본체를 때린 것으로 처리 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPreAttack(PrePlayerAttackEntityEvent event) {
        UUID owner = avatars.ownerOf(event.getAttacked());
        if (owner == null) return;
        var body = avatars.body(owner);
        if (body == null || body.equals(event.getAttacked())) return;
        event.setCancelled(true);
        event.getPlayer().attack(body);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        // 히트박스(슬라임)가 주는 접촉 피해 차단
        if (event instanceof EntityDamageByEntityEvent by && event.getEntity() instanceof Player) {
            UUID source = avatars.ownerOf(by.getDamager());
            if (source != null) event.setCancelled(true);
        }
        UUID owner = avatars.ownerOf(event.getEntity());
        if (owner == null) return;
        var body = avatars.body(owner);

        if (body == null || !body.equals(event.getEntity())) {
            event.setCancelled(true);
            // 투사체가 히트박스(슬라임)에 맞은 경우 본체로 전달
            if (body != null && event instanceof EntityDamageByEntityEvent by
                    && by.getDamager() instanceof Projectile projectile) {
                body.damage(event.getDamage(), event.getDamageSource());
                projectile.remove();
            }
            return;
        }
        AvatarSettings s = avatars.settings();
        boolean forced = event.getCause() == EntityDamageEvent.DamageCause.KILL
                || event.getCause() == EntityDamageEvent.DamageCause.VOID;
        if (!forced && (!s.killable()
                || (!s.environmentDamage() && !(event instanceof EntityDamageByEntityEvent)))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        UUID owner = avatars.ownerOf(event.getEntity());
        // 히트박스(슬라임)가 아닌 본체만
        if (owner == null || !(event.getEntity() instanceof org.bukkit.entity.Mannequin)) return;
        event.getDrops().clear();   // 장비가 중복으로 떨어지지 않도록
        event.setDroppedExp(0);
        avatars.onBodyDeath(owner, event.getEntity().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        UUID owner = avatars.ownerOf(event.getEntity());
        if (owner != null && event.getHand() != null) {
            avatars.consumeTotem(owner, event.getHand() == EquipmentSlot.OFF_HAND);
        }
    }

    // ------------------------------------------------------------ 사라짐/이탈 방지
    @EventHandler(ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) {
        if (avatars.ownerOf(event.getEntity()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicle(VehicleEnterEvent event) {
        if (avatars.ownerOf(event.getEntered()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseArmorEvent event) {
        if (avatars.ownerOf(event.getTargetEntity()) != null) event.setCancelled(true);
    }
}
