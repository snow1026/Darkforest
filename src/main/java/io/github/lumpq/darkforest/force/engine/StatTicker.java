package io.github.lumpq.darkforest.force.engine;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.api.ForceStat;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.*;

/** 플레이어와 그가 탄 탈것을 검사해 능력치를 합산/적용. 장비를 벗거나 내리면 자동으로 제거 */
public final class StatTicker implements Runnable {
    private final Map<UUID, Set<ForceStat>> touched = new HashMap<>();

    @Override
    public void run() {
        if (!ForceApi.isActive()) {   // config.yml force.enabled: false -> 적용했던 modifier 를 정리하고 대기
            if (!touched.isEmpty()) shutdown();
            return;
        }
        Set<UUID> seen = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            process(p, seen);
            if (p.getVehicle() instanceof LivingEntity mount) process(mount, seen);
        }

        // 이번 틱에 검사하지 않은 엔티티(탈것에서 내림 등)의 modifier 정리
        Iterator<Map.Entry<UUID, Set<ForceStat>>> it = touched.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Set<ForceStat>> en = it.next();
            if (seen.contains(en.getKey())) continue;
            if (Bukkit.getEntity(en.getKey()) instanceof LivingEntity le) {
                for (ForceStat s : en.getValue()) s.apply(le, Map.of());
            }
            it.remove();
        }
    }

    private void process(LivingEntity entity, Set<UUID> seen) {
        UUID id = entity.getUniqueId();
        if (!seen.add(id)) return;

        List<ForceApi.Equipped> eq = ForceApi.equipped(entity);
        Set<ForceStat> applied = touched.get(id);
        if (eq.isEmpty() && applied == null) return;

        for (ForceStat stat : ForceApi.stats()) {
            Map<String, Double> totals = null;
            for (ForceApi.Equipped e : eq) {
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
                    applied = new HashSet<>();
                    touched.put(id, applied);
                }
                applied.add(stat);
            } else if (applied != null && applied.remove(stat)) {
                stat.apply(entity, Map.of());   // 벗었거나 비활성화됨 -> 제거
            }
        }
        if (applied != null && applied.isEmpty()) touched.remove(id);
    }

    public void shutdown() {
        for (Map.Entry<UUID, Set<ForceStat>> en : touched.entrySet()) {
            if (Bukkit.getEntity(en.getKey()) instanceof LivingEntity le) {
                for (ForceStat s : en.getValue()) s.apply(le, Map.of());
            }
        }
        touched.clear();
    }
}
