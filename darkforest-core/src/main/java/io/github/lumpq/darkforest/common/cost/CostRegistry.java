package io.github.lumpq.darkforest.common.cost;

import io.github.lumpq.darkforest.common.Common;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 비용 종류 등록소. 강화(enhance)와 랜덤 인챈트(enchant)가 같은 등록소를 사용하므로
 * 한 번 등록한 비용 종류(예: 외부 플러그인의 포인트)를 두 시스템 모두에서 쓸 수 있습니다.
 * 사용 여부는 registry.yml 의 registry.costs.<id> 에서 설정합니다.
 */
public final class CostRegistry {
    private static final Map<String, CostType> TYPES = new LinkedHashMap<>();

    private CostRegistry() {}

    public static void register(CostType type) {
        if (TYPES.containsKey(type.id())) {
            throw new IllegalArgumentException("이미 등록된 비용 종류: " + type.id());
        }
        TYPES.put(type.id(), type);
    }

    public static boolean unregister(String id) { return TYPES.remove(id) != null; }

    /** 해당 플러그인이 등록한 비용 종류를 모두 해제. 하나라도 지웠으면 true */
    public static boolean unregisterAll(Plugin owner) { return TYPES.values().removeIf(c -> c.owner() == owner); }

    public static CostType get(String id) { return TYPES.get(id); }

    public static Collection<CostType> all() { return Collections.unmodifiableCollection(TYPES.values()); }

    public static void clear() { TYPES.clear(); }

    /** registry.yml registry.costs 에서 켜져 있는지 */
    public static boolean enabled(CostType type) {
        Plugin plugin = Common.plugin();
        FileConfiguration main = plugin.getConfig();
        boolean def = type.owner() == plugin || main.getBoolean("registry.auto-enable-external", true);
        return main.getBoolean("registry.costs." + type.id(), def);
    }
}
