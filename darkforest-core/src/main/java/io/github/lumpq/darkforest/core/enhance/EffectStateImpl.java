package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.enhance.lore.LoreSpecs;
import io.github.lumpq.darkforest.enhance.Active;
import io.github.lumpq.darkforest.enhance.Binding;
import io.github.lumpq.darkforest.enhance.Curve;
import io.github.lumpq.darkforest.enhance.EffectState;
import io.github.lumpq.darkforest.enhance.EnhanceApi;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.EnhanceRule;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** 효과 하나의 설정 상태입니다. 만들어진 직후에는 꺼져 있으며 {@link #load}로 설정을 채웁니다. */
final class EffectStateImpl implements EffectState {
    static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.BODY};
    private static final Set<String> RESERVED = Set.of(
            "groups", "enabled", "level", "from-level", "to-level", "total", "levels", "slots", "lore");

    private final EnhanceApi api;
    private final EnhanceEffect effect;
    private volatile boolean enabled;
    private volatile Map<String, Binding> bindings = Map.of();

    EffectStateImpl(EnhanceApi api, EnhanceEffect effect) {
        this.api = api;
        this.effect = effect;
    }

    void enabled(boolean value) { enabled = value; }

    void load(ConfigurationSection root, Logger log) {
        effect.onConfigLoad(root);
        LoreSpec rootLore = LoreSpecs.parse(root.getConfigurationSection("lore")).over(effect.defaultLore());
        Map<String, Binding> map = new HashMap<>();
        ConfigurationSection targets = root.getConfigurationSection("targets");
        if (targets != null) {
            for (String key : targets.getKeys(false)) {
                ConfigurationSection entry = targets.getConfigurationSection(key);
                if (entry == null) continue;
                try {
                    int min = minLevelOf(entry);
                    Curve curve = LevelCurve.parse(entry, min < 0 ? 1 : min);
                    List<EquipmentSlot> slots = entry.getStringList("slots").stream().map(EffectStateImpl::slotOf).toList();
                    Object settings = effect.parseSettings(entry);
                    boolean on = entry.getBoolean("enabled", true);
                    Map<String, Object> params = params(entry);
                    LoreSpec lore = LoreSpecs.parse(entry.getConfigurationSection("lore")).over(rootLore);
                    for (String group : entry.isList("groups") ? entry.getStringList("groups") : List.of(key)) {
                        map.put(group, new Binding(group, on, min, curve, slots, settings, params, lore));
                    }
                } catch (RuntimeException exception) {
                    log.warning("[" + effect.id() + "] targets." + key + " 설정 오류: " + exception.getMessage());
                }
            }
        }
        bindings = Collections.unmodifiableMap(map);
    }

    @Override public boolean enabled() { return enabled; }
    @Override public Set<String> groups() { return bindings.keySet(); }

    @Override
    public Binding bindingFor(String group) {
        Binding binding = bindings.get(group);
        return binding != null ? binding : bindings.get("*");
    }

    @Override
    public Active active(ItemStack item) {
        if (!enabled) return null;
        EnhanceRule rule = api.rule(item);
        return rule == null ? null : active(rule, api.level(item));
    }

    @Override
    public Active active(EnhanceRule rule, int level) {
        return activeFor(rule.name(), rule.maxLevel(), level);
    }

    @Override
    public Active activeForGroup(String group, int level) {
        EnhanceRule rule = api.rule(group);
        return activeFor(group, rule != null ? rule.maxLevel() : api.maxLevel(), level);
    }

    private Active activeFor(String group, int max, int level) {
        if (!enabled || level <= 0 || !api.isActive()) return null;
        Binding binding = bindingFor(group);
        if (binding == null || !binding.enabled() || level < binding.minLevelFor(max)) return null;
        return new Active(effect, binding, level, binding.curve().at(level, max));
    }

    @Override
    public List<Active> activeOn(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (!enabled || equipment == null) return List.of();
        List<Active> out = null;
        for (EquipmentSlot slot : SLOTS) {
            if (slot == EquipmentSlot.BODY && entity instanceof Player) continue;
            ItemStack item = equipment.getItem(slot);
            Active active = active(item);
            if (active != null && active.binding().allows(slot, item.getType())) {
                if (out == null) out = new ArrayList<>();
                out.add(active);
            }
        }
        return out == null ? List.of() : out;
    }

    private int minLevelOf(ConfigurationSection entry) {
        if (entry.isString("level")) {
            String value = entry.getString("level", "max").trim();
            return value.equalsIgnoreCase("max") ? -1 : Integer.parseInt(value);
        }
        if (entry.isInt("level")) return entry.getInt("level");
        if (entry.contains("from-level")) return entry.getInt("from-level");
        return effect.defaultMinLevel();
    }

    /** lore 템플릿에서 치환자로 쓸 수 있는 효과 전용 설정값 */
    private static Map<String, Object> params(ConfigurationSection entry) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : entry.getKeys(false)) {
            if (RESERVED.contains(key)) continue;
            Object value = entry.get(key);
            if (value instanceof Number || value instanceof String || value instanceof Boolean) out.put(key, value);
        }
        return Collections.unmodifiableMap(out);
    }

    private static EquipmentSlot slotOf(String value) {
        return switch (value.trim().toUpperCase(Locale.ROOT)) {
            case "MAINHAND", "MAIN_HAND" -> EquipmentSlot.HAND;
            case "OFFHAND" -> EquipmentSlot.OFF_HAND;
            case String other -> EquipmentSlot.valueOf(other);
        };
    }
}
