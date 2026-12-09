package io.github.lumpq.darkforest.force.stat;

import io.github.lumpq.darkforest.force.api.Active;
import io.github.lumpq.darkforest.force.api.AttributeMod;
import io.github.lumpq.darkforest.force.api.AttributeStat;
import io.github.lumpq.darkforest.force.api.Binding;
import io.github.lumpq.darkforest.force.api.ForceStat;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/**
 * 공격피해 증가
 *  melee  + flat    : attribute(attack_damage), 메인핸드 틱 검사
 *  melee  + percent : 피해 이벤트에서 적용, 메인핸드 확인
 *  ranged + 둘 다   : 발사 순간 수치를 투사체에 기록 -> 피해 이벤트에서 투사체 값 적용 (아이템 교체 부정행위 방지)
 */
public final class DamageStat extends ForceStat implements Listener {
    public enum Kind { MELEE, RANGED }

    private record Settings(Kind kind, AttributeStat.Mode mode) {}

    private static final String MELEE_FLAT = "melee-flat";

    private final NamespacedKey flatKey;
    private final NamespacedKey keyPct;
    private final NamespacedKey keyFlat;
    private volatile Attribute attribute;

    public DamageStat(Plugin owner) {
        super(owner, "damage-boost");
        this.flatKey = new NamespacedKey(owner, "force_damage-boost_flat");
        this.keyPct = new NamespacedKey(owner, "ranged_pct");
        this.keyFlat = new NamespacedKey(owner, "ranged_flat");
    }

    @Override
    protected void onConfigLoad(ConfigurationSection root) {
        attribute = AttributeStat.lookup(root.getString("attribute", "attack_damage"));
    }

    @Override
    protected Object parseSettings(ConfigurationSection e) {
        Kind kind = "ranged".equalsIgnoreCase(e.getString("kind", "melee")) ? Kind.RANGED : Kind.MELEE;
        return new Settings(kind, AttributeStat.Mode.parse(e.getString("mode"), AttributeStat.Mode.PERCENT));
    }

    // melee + flat 만 틱 합산(attribute). 나머지는 이벤트로 처리
    @Override
    public String bucket(Binding binding) {
        Settings s = (Settings) binding.settings();
        return s.kind() == Kind.MELEE && s.mode() == AttributeStat.Mode.FLAT ? MELEE_FLAT : null;
    }

    @Override
    public void apply(LivingEntity entity, Map<String, Double> totals) {
        Attribute attr = attribute;
        AttributeInstance inst = attr != null ? entity.getAttribute(attr) : null;
        if (inst == null) return;
        AttributeStat.setModifier(inst, flatKey, AttributeModifier.Operation.ADD_NUMBER,
                totals.getOrDefault(MELEE_FLAT, 0.0));
    }

    /** 근접 고정 수치 = 공격 피해 +N, 근접 % = 최종 공격 피해 ×(1+N%). 원거리는 attribute 가 없으므로 일반 lore 줄로 표시 */
    @Override
    public List<AttributeMod> vanillaMods(Active a) {
        Attribute attr = attribute;
        Settings s = a.settings(Settings.class);
        if (attr == null || s.kind() != Kind.MELEE) return List.of();
        return s.mode() == AttributeStat.Mode.FLAT
                ? List.of(new AttributeMod(attr, AttributeModifier.Operation.ADD_NUMBER, a.value()))
                : List.of(new AttributeMod(attr, AttributeModifier.Operation.MULTIPLY_SCALAR_1, a.value() / 100.0));
    }

    // 발사 순간 수치 기록
    @Override
    public void tagProjectile(Projectile projectile, ItemStack weapon) {
        Active a = active(weapon);
        if (a == null) return;
        Settings s = a.settings(Settings.class);
        if (s.kind() != Kind.RANGED) return;
        PersistentDataContainer pdc = projectile.getPersistentDataContainer();
        if (s.mode() == AttributeStat.Mode.PERCENT) pdc.set(keyPct, PersistentDataType.DOUBLE, a.value());
        else pdc.set(keyFlat, PersistentDataType.DOUBLE, a.value());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!enabled()) return;
        double pct = 0;
        double flat = 0;

        if (e.getDamager() instanceof Projectile proj) {
            PersistentDataContainer pdc = proj.getPersistentDataContainer();
            Double p = pdc.get(keyPct, PersistentDataType.DOUBLE);
            Double f = pdc.get(keyFlat, PersistentDataType.DOUBLE);
            if (p != null) pct = p;
            if (f != null) flat = f;
        } else if (e.getDamager() instanceof LivingEntity attacker) {
            if (e.getCause() == EntityDamageEvent.DamageCause.THORNS) return;
            for (Active a : activeOn(attacker)) {
                Settings s = a.settings(Settings.class);
                if (s.kind() == Kind.MELEE && s.mode() == AttributeStat.Mode.PERCENT) pct += a.value();
            }
        }
        if (pct == 0 && flat == 0) return;
        e.setDamage((e.getDamage() + flat) * (1.0 + pct / 100.0));
    }
}
