package io.github.lumpq.darkforest.core.enhance.engine;

import io.github.lumpq.darkforest.core.enhance.EnhanceApiImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceStat;
import io.github.lumpq.darkforest.enhance.EquippedItem;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.plugin.Plugin;

import java.util.*;

/** 플레이어와 그가 탄 탈것을 검사해 능력치를 합산/적용. 장비를 벗거나 내리면 자동으로 제거 */
public final class StatTicker implements Runnable, Listener {
    private final Plugin plugin;
    private final EnhanceApiImpl enhanceApi;
    private final Map<UUID, Set<EnhanceStat>> touched = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, LivingEntity> entities = new java.util.concurrent.ConcurrentHashMap<>();
    private final Set<UUID> refreshScheduled = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final String modifierNamespace;

    public StatTicker(Plugin plugin, EnhanceApiImpl enhanceApi) {
        this.plugin = plugin;
        this.enhanceApi = enhanceApi;
        this.modifierNamespace = new NamespacedKey(plugin, "enhance_cleanup").getNamespace();
        for (Player player : Bukkit.getOnlinePlayers()) clearManagedModifiers(player);
    }

    @Override
    public void run() {
        if (!enhanceApi.isActive()) {   // config.yml enhance.enabled: false -> 적용했던 modifier 를 정리하고 대기
            if (!touched.isEmpty()) shutdown();
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            Scheduler.runEntity(plugin, p, () -> {
                process(p);
                if (p.getVehicle() instanceof LivingEntity mount) process(mount);
            });
        }
    }

    private void process(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        entities.put(id, entity);

        List<EquippedItem> eq = enhanceApi.equipped(entity);
        Set<EnhanceStat> applied = touched.get(id);
        if (eq.isEmpty() && applied == null) {
            entities.remove(id);
            return;
        }

        for (EnhanceStat stat : EnhanceApi.get().stats()) {
            Map<String, Double> totals = null;
            for (EquippedItem e : eq) {
                Active a = stat.active(e.rule(), e.level());
                if (a == null || !a.binding().allows(e.slot(), e.item().getType())) continue;
                String bucket = stat.bucket(a.binding());
                if (bucket == null) continue;
                if (totals == null) totals = new HashMap<>();
                totals.merge(bucket, a.value(), Double::sum);
            }
            if (totals != null) {
                stat.apply(entity, totals);
                if (applied == null) {
                    applied = java.util.concurrent.ConcurrentHashMap.newKeySet();
                    touched.put(id, applied);
                }
                applied.add(stat);
            } else if (applied != null && applied.remove(stat)) {
                stat.apply(entity, Map.of());   // 벗었거나 비활성화됨 -> 제거
            }
        }
        if (applied != null) {
            applied.removeIf(stat -> {
                if (enhanceApi.stat(stat.id()) == stat) return false;
                stat.apply(entity, Map.of());   // 애드온이 꺼져 등록이 해제된 능력치
                return true;
            });
            if (applied.isEmpty()) touched.remove(id);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        refreshScheduled.remove(player.getUniqueId());
        clear(player);
        if (player.getVehicle() instanceof LivingEntity mount) clear(mount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeldItemChange(PlayerItemHeldEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHandSwap(PlayerSwapHandItemsEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemBreak(PlayerItemBreakEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        clearManagedModifiers(player);
        scheduleRefresh(player);
    }

    private void clearManagedModifiers(LivingEntity entity) {
        for (Attribute attribute : Registry.ATTRIBUTE) {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance == null) continue;
            for (AttributeModifier modifier : new ArrayList<>(instance.getModifiers())) {
                if (isManagedModifier(modifier.getKey(), modifierNamespace)) instance.removeModifier(modifier);
            }
        }
    }

    static boolean isManagedModifier(NamespacedKey key, String namespace) {
        return key.getNamespace().equals(namespace) && key.getKey().startsWith("enhance_");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldChange(PlayerChangedWorldEvent event) { scheduleRefresh(event.getPlayer()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (event.getEntered() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVehicleExit(VehicleExitEvent event) {
        if (event.getVehicle() instanceof LivingEntity mount) clear(mount);
        if (event.getExited() instanceof Player player) scheduleRefresh(player);
    }

    private void scheduleRefresh(Player player) {
        UUID id = player.getUniqueId();
        if (!refreshScheduled.add(id)) return;
        Scheduler.runEntityLater(plugin, player, () -> {
            refreshScheduled.remove(id);
            if (!enhanceApi.isActive()) {
                clear(player);
                return;
            }
            process(player);
            if (player.getVehicle() instanceof LivingEntity mount) process(mount);
        }, 1L);
    }

    private void clear(LivingEntity entity) {
        Set<EnhanceStat> applied = touched.remove(entity.getUniqueId());
        entities.remove(entity.getUniqueId());
        if (applied != null) for (EnhanceStat stat : applied) stat.apply(entity, Map.of());
    }

    public void shutdown() {
        for (UUID id : new ArrayList<>(touched.keySet())) {
            LivingEntity entity = entities.get(id);
            if (entity == null) continue;
            try {
                clear(entity);
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().warning("종료 중 능력치 modifier 정리에 실패했습니다 (" + id + "): " + error.getMessage());
                try {
                    clearManagedModifiers(entity);
                } catch (RuntimeException | LinkageError cleanupError) {
                    plugin.getLogger().warning("종료 중 modifier 강제 정리도 실패했습니다 (" + id + "): " + cleanupError.getMessage());
                }
                touched.remove(id);
                entities.remove(id);
            }
        }
        touched.clear();
        entities.clear();
    }
}
