package io.github.lumpq.darkforest.core.cost;

import io.github.lumpq.darkforest.cost.CostRegistry;
import io.github.lumpq.darkforest.cost.CostType;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 비용 종류 registry 구현입니다. 등록 내용이 바뀌면 비용 설정을 다시 읽도록 알립니다. */
public final class CostRegistryImpl implements CostRegistry {
    private final Plugin plugin;
    private final Runnable onChange;
    private final Map<String, CostType> types = new LinkedHashMap<>();

    public CostRegistryImpl(Plugin plugin, Runnable onChange) {
        this.plugin = plugin;
        this.onChange = onChange;
    }

    @Override
    public void register(CostType type) {
        if (types.putIfAbsent(type.id(), type) != null) {
            throw new IllegalArgumentException("이미 등록된 비용 종류: " + type.id());
        }
        onChange.run();
    }

    @Override
    public boolean unregister(String id) {
        if (types.remove(id) == null) return false;
        onChange.run();
        return true;
    }

    /** 플러그인이 등록한 비용 종류를 모두 해제 */
    public void releaseAll(Plugin owner) {
        if (types.values().removeIf(type -> type.owner() == owner)) onChange.run();
    }

    public void clear() { types.clear(); }

    @Override public CostType get(String id) { return types.get(id); }
    @Override public Collection<CostType> all() { return Collections.unmodifiableCollection(types.values()); }

    @Override
    public boolean isEnabled(CostType type) {
        FileConfiguration main = plugin.getConfig();
        boolean def = type.owner() == plugin || main.getBoolean("registry.auto-enable-external", true);
        return main.getBoolean("registry.costs." + type.id(), def);
    }
}
