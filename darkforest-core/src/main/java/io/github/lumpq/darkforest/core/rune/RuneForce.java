package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.rune.event.RuneDamageEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.ToDoubleFunction;

/** 룬이 대상에게 주는 힘: 맞을 적을 고르고, 피해와 회복을 줌 */
final class RuneForce {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final RuneService runes;
    /** 지금 스레드가 고정 피해를 주는 중인지. 피해 이벤트는 같은 스레드에서 바로 불림 */
    private final ThreadLocal<Boolean> pure = ThreadLocal.withInitial(() -> false);
    /** 치유 감소를 알아내는 방법 */
    private final ToDoubleFunction<LivingEntity> healing;

    /** 두 사람이 서로 직접 때리며 싸우는 중인지 */
    private final BiPredicate<Player, Player> fighting;

    /** @param healing 회복량에 곱할 값 */
    RuneForce(DarkforestImpl darkforest, RuneService runes, ToDoubleFunction<LivingEntity> healing, BiPredicate<Player, Player> fighting) {
        this.fighting = fighting;
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.runes = runes;
        this.healing = healing;
    }

    boolean pure() { return pure.get(); }

    private boolean option(String name, boolean fallback) { return runes.config().getBoolean("combat." + name, fallback); }

    // ------------------------------------------------------------ 맞을 적
    boolean family(Player player, Player other) {
        if (darkforest.familyService() == null) return false;
        FamilyData own = darkforest.familyService().familyOf(player.getUniqueId());
        FamilyData theirs = darkforest.familyService().familyOf(other.getUniqueId());
        return own != null && theirs != null && own.familyName().equalsIgnoreCase(theirs.familyName());
    }

    /** 같은 가문에게도 룬이 통하는지. direct 면 직접 때려 싸움이 붙은 상대에게만 */
    private boolean spared(Player caster, Player other) {
        if (!family(caster, other)) return false;
        return switch (runes.config().getString("combat.family", "direct").toLowerCase(java.util.Locale.ROOT)) {
            case "all" -> false;
            case "none" -> true;
            default -> !fighting.test(caster, other);
        };
    }

    /** 함께 지킬 사람인지: 자신이거나, 싸우고 있지 않은 같은 가문 */
    boolean allied(Player owner, Player other) { return owner == other || family(owner, other) && !harmable(owner, other); }

    /** 룬으로 해칠 수 있는 대상인지. 직접 때린 상대에게도 적용 */
    boolean harmable(Player caster, Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity == caster || living.isDead() || !living.isValid() || living.isInvulnerable() || living instanceof ArmorStand) return false;
        if (living instanceof Player other) {
            return other.getWorld().getPVP() && (other.getGameMode() == GameMode.SURVIVAL || other.getGameMode() == GameMode.ADVENTURE) && !spared(caster, other);
        }
        return !(living instanceof Tameable pet) || !pet.isTamed() || pet.getOwner() == null || !(pet.getOwner() instanceof Player owner) || owner != caster && !family(caster, owner);
    }

    /** 범위 기술이 스스로 찾는 적. 플레이어와 적대적인 몹만. 가까운 순서 */
    List<LivingEntity> enemies(Player caster, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof Player) && !(entity instanceof Enemy && option("hit-mobs", true))) continue;
            if (harmable(caster, entity) && entity.getLocation().distanceSquared(center) <= radius * radius) out.add((LivingEntity) entity);
        }
        out.sort(Comparator.comparingDouble(entity -> entity.getLocation().distanceSquared(center)));
        return out;
    }

    // ------------------------------------------------------------ 피해
    /** 방어구로 줄어든 피해. 바닐라의 공식과 같음 */
    static double armored(double damage, double armor, double toughness) {
        double left = Math.clamp(armor - damage / (2 + toughness / 4), armor * 0.2, 20);
        return damage * (1 - left / 25);
    }

    private static double value(LivingEntity entity, Attribute attribute) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? 0 : instance.getValue();
    }

    void damage(Player caster, LivingEntity target, double amount, boolean pure) { damage(caster, target, amount, pure, hit -> { }); }

    /**
     * 원래 공격의 무적 시간을 지우거나 새로 걸지 않아, 이어지는 보통 공격이 막히지 않고 여러 번 겹쳐도 모두 들어감
     *
     * @param pure true면 방어구, 보호 인챈트, 저항을 모두 무시하는 고정 피해
     * @param then 실제로 맞은 뒤에 할 일. 다른 플러그인이 피해를 막으면 하지 않음
     */
    void damage(Player caster, LivingEntity target, double amount, boolean pure, Consumer<LivingEntity> then) { damage(caster, target, amount, pure, then, dealt -> { }); }

    /** @param took 실제로 깎인 체력을 받음. 맞고 죽었을 때도 부름 */
    void damage(Player caster, LivingEntity target, double amount, boolean pure, Consumer<LivingEntity> then, DoubleConsumer took) {
        if (amount <= 0) return;
        double cap = runes.config().getDouble("combat.max-damage", 9);
        double full = cap > 0 ? Math.min(cap, amount) : amount;
        Scheduler.runEntity(plugin, target, () -> { // 계기가 된 피해 처리가 끝난 뒤
            if (!harmable(caster, target)) return;
            RuneDamageEvent event = new RuneDamageEvent(caster, target, full);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !(event.getDamage() > 0)) return;
            int ticks = target.getNoDamageTicks();
            double last = target.getLastDamage();
            double before = target.getHealth() + target.getAbsorptionAmount();
            double dealt = pure ? event.getDamage() : armored(event.getDamage(), value(target, Attribute.ARMOR), value(target, Attribute.ARMOR_TOUGHNESS));
            target.setNoDamageTicks(0);
            this.pure.set(pure);
            try {
                target.damage(dealt, DamageSource.builder(DamageType.MAGIC).withCausingEntity(caster).withDirectEntity(caster).build());
            } finally {
                this.pure.remove();
            }
            double left = target.isDead() ? 0 : target.getHealth() + target.getAbsorptionAmount();
            boolean hurt = left < before;
            if (hurt) took.accept(before - left);
            if (target.isDead()) return;
            target.setNoDamageTicks(ticks);
            target.setLastDamage(last);
            if (hurt) then.accept(target);
        });
    }

    /** 남은 체력을 모두 깎음. 한 번에 줄 수 있는 피해의 제한을 받지 않음. 토템은 막을 수 있음 */
    void finish(Player caster, LivingEntity target) {
        if (!harmable(caster, target)) return;
        target.setNoDamageTicks(0);
        pure.set(true);
        try {
            target.damage(target.getHealth() + target.getAbsorptionAmount() + 1, DamageSource.builder(DamageType.MAGIC).withCausingEntity(caster).withDirectEntity(caster).build());
        } finally {
            pure.remove();
        }
    }

    // ------------------------------------------------------------ 회복과 움직임
    void heal(LivingEntity entity, double amount) {
        AttributeInstance max = entity.getAttribute(Attribute.MAX_HEALTH);
        double healed = amount * healing.applyAsDouble(entity);
        if (healed > 0 && max != null && !entity.isDead() && entity.getHealth() > 0) entity.setHealth(Math.min(max.getValue(), entity.getHealth() + healed));
    }

    /** 노란 체력. 이미 더 많이 있으면 그대로 */
    void absorb(Player player, double amount, int ticks) {
        if (amount <= 0 || player.getAbsorptionAmount() >= amount) return;
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, Math.max(1, ticks), Math.max(0, (int) Math.ceil(amount / 4) - 1), false, false, true));
        AttributeInstance max = player.getAttribute(Attribute.MAX_ABSORPTION);
        player.setAbsorptionAmount(max == null ? amount : Math.min(amount, max.getValue()));
    }

    /** 해로운 효과 하나를 씻어 냄. 파일런 보호 구역이 거는 디버프는 주변 효과(ambient)라서 씻을 수 없음 */
    void wash(Player player) {
        for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) {
            if (effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL || effect.isAmbient() || effect.getDuration() < 0 || effect.getDuration() >= 1200) continue;
            player.removePotionEffect(effect.getType());
            return;
        }
        player.setFireTicks(0);
    }

    /** from 의 반대쪽으로 밀어냄. 밀치기 저항을 따름 */
    void push(LivingEntity target, Location from, double power, double lift) {
        double left = 1 - Math.clamp(value(target, Attribute.KNOCKBACK_RESISTANCE), 0, 1);
        Vector way = target.getLocation().toVector().subtract(from.toVector()).setY(0);
        if (way.lengthSquared() < 0.01) way = new Vector();
        else way.normalize().multiply(power * left);
        target.setVelocity(target.getVelocity().add(way.setY(lift * left)));
    }
}
