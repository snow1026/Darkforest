package io.github.lumpq.darkforest.force.engine;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.api.ForceStat;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.*;

/** 플레이어와 그가 탄 탈것을 검사해 능력치를 합산/적용. 장비를 벗거나 내리면 자동으로 제거 */
public final class StatTicker implements Runnable, Listener {
    private final Map<UUID, Set<ForceStat>> touched = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, LivingEntity> entities = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void run() {
        if (!ForceApiEngine.isActive()) {   // config.yml force.enabled: false -> 적용했던 modifier 를 정리하고 대기
            if (!touched.isEmpty()) shutdown();
            return;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            PlatformScheduler.runEntity(p, () -> {
                process(p);
                if (p.getVehicle() instanceof LivingEntity mount) process(mount);
            });
        }
    }

    private void process(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        entities.put(id, entity);

        List<ForceApiEngine.Equipped> eq = ForceApiEngine.equipped(entity);
        Set<ForceStat> applied = touched.get(id);
        if (eq.isEmpty() && applied == null) return;

        for (ForceStat stat : ForceApiEngine.stats()) {
            Map<String, Double> totals = null;
            for (ForceApiEngine.Equipped e : eq) {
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
        if (applied != null && applied.isEmpty()) touched.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        clear(player);
        if (player.getVehicle() instanceof LivingEntity mount) clear(mount);
    }

    private void clear(LivingEntity entity) {
        Set<ForceStat> applied = touched.remove(entity.getUniqueId());
        entities.remove(entity.getUniqueId());
        if (applied != null) for (ForceStat stat : applied) stat.apply(entity, Map.of());
    }

    public void shutdown() {
        for (Map.Entry<UUID, Set<ForceStat>> en : touched.entrySet()) {
            LivingEntity entity = entities.get(en.getKey());
            if (entity != null) {
                PlatformScheduler.runEntity(entity, () -> clear(entity));
            }
        }
        touched.clear();
    }
}
