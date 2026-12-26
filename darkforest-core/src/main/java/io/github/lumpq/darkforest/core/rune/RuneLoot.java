package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBook.Element;
import io.github.lumpq.darkforest.core.rune.RuneBook.Grade;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Enemy;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 구조물 상자와 몬스터에게서 룬을 얻습니다. 설정은 runes.yml 의 loot */
public final class RuneLoot implements Listener {
    private final RuneService runes;
    private final NamespacedKey spawnerKey;

    public RuneLoot(DarkforestImpl darkforest, RuneService runes) {
        this.runes = runes;
        this.spawnerKey = new NamespacedKey(darkforest.plugin(), "rune_spawner");
    }

    private ConfigurationSection config() { return runes.config().getConfigurationSection("loot"); }
    private boolean active() { return runes.enabled() && config() != null && config().getBoolean("enabled", true); }

    @EventHandler(ignoreCancelled = true)
    public void onLoot(LootGenerateEvent event) {
        if (!active() || event.isPlugin()) return;
        ConfigurationSection s = match(config().getConfigurationSection("structures"), event.getLootTable().getKey().getKey());
        if (s == null) return;
        Rune rune = pick(runes.book(), s, ThreadLocalRandom.current().nextDouble(100), ThreadLocalRandom.current().nextDouble());
        if (rune != null) event.getLoot().add(runes.create(rune, 1));
    }

    /** @return 그 전리품 표에 처음 맞는 항목. 없으면 null */
    static ConfigurationSection match(ConfigurationSection structures, String table) {
        if (structures != null) for (String id : structures.getKeys(false)) {
            for (String pattern : structures.getStringList(id + ".tables")) {
                if (pattern.endsWith("*") ? table.startsWith(pattern.substring(0, pattern.length() - 1)) : table.equals(pattern)) return structures.getConfigurationSection(id);
            }
        }
        return null;
    }

    /**
     * 높은 등급부터 확률을 차례로 견줌
     *
     * @param first 등급을 고르는 0 이상 100 미만의 수
     * @param second 속성을 고르는 0 이상 1 미만의 수
     * @return 나온 룬. 나오지 않았으면 null
     */
    static Rune pick(RuneBook book, ConfigurationSection s, double first, double second) {
        double at = first;
        for (Grade grade : List.of(Grade.values()).reversed()) {
            at -= Math.max(0, s.getDouble("chances." + grade.key(), 0));
            if (at >= 0) continue;
            List<String> only = s.getStringList("elements");
            List<Element> elements = new ArrayList<>(book.elements());
            elements.removeIf(element -> !element.grades().contains(grade) || !only.isEmpty() && !only.contains(element.id()));
            return elements.isEmpty() ? null : new Rune(book, elements.get((int) (second * elements.size())), grade);
        }
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.TRIAL_SPAWNER)
            event.getEntity().getPersistentDataContainer().set(spawnerKey, PersistentDataType.BYTE, (byte) 1);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Enemy) || event.getEntity().getKiller() == null || !active()) return;
        ConfigurationSection s = config().getConfigurationSection("mobs");
        if (s == null || !s.getBoolean("enabled", true) || !s.getBoolean("allow-spawner", false) && event.getEntity().getPersistentDataContainer().has(spawnerKey, PersistentDataType.BYTE)) return;
        Rune rune = pick(runes.book(), s, ThreadLocalRandom.current().nextDouble(100), ThreadLocalRandom.current().nextDouble());
        if (rune != null) event.getDrops().add(runes.create(rune, 1));
    }
}
