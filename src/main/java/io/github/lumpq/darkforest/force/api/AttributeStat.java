package io.github.lumpq.darkforest.force.api;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * attribute 를 올리는 능력치 (포션 효과 미사용).
 * mode: percent = 기본값의 % 증가 (ADD_SCALAR), flat = 수치 그대로 더함 (ADD_NUMBER)
 */
public class AttributeStat extends ForceStat {
    public enum Mode {
        PERCENT, FLAT;

        public static Mode parse(String s, Mode def) {
            if (s == null) return def;
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return def;
            }
        }
    }

    private final String defaultAttribute;
    private final Mode defaultMode;
    private final NamespacedKey pctKey;
    private final NamespacedKey flatKey;
    private volatile Attribute attribute;

    public AttributeStat(Plugin owner, String id, String defaultAttribute, Mode defaultMode) {
        super(owner, id);
        this.defaultAttribute = defaultAttribute;
        this.defaultMode = defaultMode;
        this.pctKey = new NamespacedKey(owner, "force_" + id + "_pct");
        this.flatKey = new NamespacedKey(owner, "force_" + id + "_flat");
    }

    @Override
    protected void onConfigLoad(ConfigurationSection root) {
        String name = root.getString("attribute", defaultAttribute);
        attribute = lookup(name);
        if (attribute == null) {
            owner().getLogger().warning("[" + id() + "] 알 수 없는 attribute: " + name);
        }
    }

    @Override
    protected Object parseSettings(ConfigurationSection entry) {
        return Mode.parse(entry.getString("mode"), defaultMode);
    }

    @Override
    public String bucket(Binding binding) {
        return ((Mode) binding.settings()).name();
    }

    @Override
    public void apply(LivingEntity entity, Map<String, Double> totals) {
        Attribute attr = attribute;
        AttributeInstance inst = attr != null ? entity.getAttribute(attr) : null;
        if (inst == null) return;
        setModifier(inst, pctKey, AttributeModifier.Operation.ADD_SCALAR,
                totals.getOrDefault(Mode.PERCENT.name(), 0.0) / 100.0);
        setModifier(inst, flatKey, AttributeModifier.Operation.ADD_NUMBER,
                totals.getOrDefault(Mode.FLAT.name(), 0.0));
    }

    @Override
    public List<AttributeMod> vanillaMods(Active a) {
        Attribute attr = attribute;
        if (attr == null) return List.of();
        Mode mode = (Mode) a.binding().settings();
        return mode == Mode.PERCENT
                ? List.of(new AttributeMod(attr, AttributeModifier.Operation.ADD_SCALAR, a.value() / 100.0))
                : List.of(new AttributeMod(attr, AttributeModifier.Operation.ADD_NUMBER, a.value()));
    }

    /** "attack_speed", "generic.attack_speed", "minecraft:attack_speed" 모두 허용 */
    public static Attribute lookup(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase(Locale.ROOT);
        int dot = n.indexOf('.');
        if (dot >= 0 && !n.contains(":")) n = n.substring(dot + 1);
        NamespacedKey key = n.contains(":") ? NamespacedKey.fromString(n) : NamespacedKey.minecraft(n);
        return key == null ? null : Registry.ATTRIBUTE.get(key);
    }

    /** key 로 식별되는 임시(transient) modifier 를 설정. amount 가 0 이면 제거 */
    public static void setModifier(AttributeInstance inst, NamespacedKey key,
                                   AttributeModifier.Operation op, double amount) {
        AttributeModifier existing = null;
        for (AttributeModifier m : inst.getModifiers()) {
            if (m.getKey().equals(key)) { existing = m; break; }
        }
        if (amount == 0) {
            if (existing != null) inst.removeModifier(existing);
            return;
        }
        if (existing != null) {
            if (existing.getOperation() == op && Math.abs(existing.getAmount() - amount) < 1e-9) return;
            inst.removeModifier(existing);
        }
        inst.addTransientModifier(new AttributeModifier(key, amount, op, EquipmentSlotGroup.ANY));
    }
}
