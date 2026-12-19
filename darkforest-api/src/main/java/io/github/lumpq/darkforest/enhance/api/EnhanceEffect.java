package io.github.lumpq.darkforest.enhance.api;

import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.logging.Logger;

/** Base type for a custom enhancement stat or skill. */
public abstract class EnhanceEffect {
    private static final EquipmentSlot[] SCAN = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.BODY};
    private static final Set<String> RESERVED = Set.of(
            "groups", "enabled", "level", "from-level", "to-level", "total", "levels", "slots", "lore");

    private final Plugin owner;
    private final String id;
    private volatile boolean enabled = true;
    private volatile Map<String, Binding> bindings = Map.of();

    protected EnhanceEffect(Plugin owner, String id) {
        this.owner = Objects.requireNonNull(owner);
        this.id = Objects.requireNonNull(id);
    }

    public final Plugin owner() { return owner; }
    public final String id() { return id; }
    public final boolean enabled() { return enabled; }
    final void setEnabled(boolean enabled) { this.enabled = enabled; }
    public final void configureEnabled(boolean enabled) { setEnabled(enabled); }

    public abstract String folder();

    public String defaultResource() { return "enhance/" + folder() + "/" + id + ".yml"; }

    protected int defaultMinLevel() { return 1; }

    protected void onConfigLoad(ConfigurationSection root) {}

    protected Object parseSettings(ConfigurationSection entry) { return null; }

    protected LoreSpec defaultLore() {
        return new LoreSpec(true, id, null, null, "", 2, 1.0, List.of(), null, null);
    }

    public List<Component> loreLines(LoreContext context) {
        return EnhanceRuntime.current().defaultLoreLines(this, context);
    }

    public void onUnload() {}

    final void load(ConfigurationSection root, Logger log) {
        onConfigLoad(root);
        LoreSpec rootLore = LoreSpec.parse(root.getConfigurationSection("lore")).over(defaultLore());
        Map<String, Binding> map = new HashMap<>();
        ConfigurationSection targets = root.getConfigurationSection("targets");
        if (targets != null) {
            for (String key : targets.getKeys(false)) {
                ConfigurationSection entry = targets.getConfigurationSection(key);
                if (entry == null) continue;
                try {
                    List<String> groups = entry.isList("groups") ? entry.getStringList("groups") : List.of(key);
                    int min = minLevelOf(entry);
                    Curve curve = Curve.parse(entry, min < 0 ? 1 : min);
                    List<EquipmentSlot> slots = new ArrayList<>();
                    for (String slot : entry.getStringList("slots")) slots.add(slotOf(slot));
                    Object settings = parseSettings(entry);
                    boolean on = entry.getBoolean("enabled", true);
                    Map<String, Object> params = params(entry);
                    LoreSpec lore = LoreSpec.parse(entry.getConfigurationSection("lore")).over(rootLore);
                    for (String group : groups) {
                        map.put(group, new Binding(group, on, min, curve, List.copyOf(slots), settings, params, lore));
                    }
                } catch (RuntimeException exception) {
                    log.warning("[" + id + "] targets." + key + " 설정 오류: " + exception.getMessage());
                }
            }
        }
        bindings = map;
    }

    public final void loadConfiguration(ConfigurationSection root, Logger log) { load(root, log); }

    private static Map<String, Object> params(ConfigurationSection entry) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String key : entry.getKeys(false)) {
            if (RESERVED.contains(key)) continue;
            Object value = entry.get(key);
            if (value instanceof Number || value instanceof String || value instanceof Boolean) out.put(key, value);
        }
        return Collections.unmodifiableMap(out);
    }

    private int minLevelOf(ConfigurationSection entry) {
        if (entry.isString("level")) {
            String value = entry.getString("level", "max").trim();
            return value.equalsIgnoreCase("max") ? -1 : Integer.parseInt(value);
        }
        if (entry.isInt("level")) return entry.getInt("level");
        if (entry.contains("from-level")) return entry.getInt("from-level");
        return defaultMinLevel();
    }

    private static EquipmentSlot slotOf(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        switch (normalized) {
            case "MAINHAND", "MAIN_HAND" -> normalized = "HAND";
            case "OFFHAND" -> normalized = "OFF_HAND";
            default -> { }
        }
        return EquipmentSlot.valueOf(normalized);
    }

    public final Set<String> groups() { return Collections.unmodifiableSet(bindings.keySet()); }

    public final Binding bindingFor(String group) {
        Binding binding = bindings.get(group);
        return binding != null ? binding : bindings.get("*");
    }

    public final Active active(ItemStack item) {
        EnhanceRuntime runtime = EnhanceRuntime.current();
        EnhanceRule rule = runtime.ruleOf(item);
        return rule == null ? null : active(rule, runtime.level(item));
    }

    public final Active active(EnhanceRule rule, int level) {
        return activeFor(rule.name(), rule.maxLevel(), level);
    }

    public final Active activeForGroup(String group, int level) {
        EnhanceRuntime runtime = EnhanceRuntime.current();
        EnhanceRule rule = runtime.ruleByName(group);
        return activeFor(group, rule != null ? rule.maxLevel() : runtime.maxLevel(), level);
    }

    private Active activeFor(String group, int max, int level) {
        if (!enabled || level <= 0 || !EnhanceRuntime.current().isActive()) return null;
        Binding binding = bindingFor(group);
        if (binding == null || !binding.enabled() || level < binding.minLevelFor(max)) return null;
        return new Active(this, binding, level, binding.curve().at(level, max));
    }

    public final List<Active> activeOn(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return List.of();
        List<Active> out = null;
        for (EquipmentSlot slot : SCAN) {
            ItemStack item = equipment.getItem(slot);
            Active active = active(item);
            if (active != null && active.binding().allows(slot, item.getType())) {
                if (out == null) out = new ArrayList<>();
                out.add(active);
            }
        }
        return out == null ? List.of() : out;
    }
}
