package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import static io.github.lumpq.darkforest.core.rune.RuneBook.ARMOR_PIECES;

/** 손에 든 무기와 입은 갑옷에 새긴 룬의 전투 효과. 수치는 모두 runes.yml 의 elements */
public final class RuneCombat implements Listener {
    /** 갑옷에 새겨 부위마다 수치를 더하는 속성 */
    private static final List<String> ARMOR = List.of("steel", "water");
    private static final int VENOM = 0x86d828, AMBER = 0xd89a4a;

    /** 짧은 시간에 입힌 피해 */
    private record Blow(UUID target, long at, double damage) {}
    /** 적에게 쌓인 서리. immune 은 다시 쌓일 수 있는 시각 */
    private record Frost(int stacks, long until, long immune) {}

    /** 한 사람의 전투 상태. 그 사람이 있는 스레드에서만 고침 */
    private static final class Fighter {
        volatile long until;
        /** 싸우고 있는 상대. 모두 죽으면 바로 전투가 끝남 */
        final Set<UUID> foes = ConcurrentHashMap.newKeySet();
        /** 마지막으로 때린 적 */
        LivingEntity target;
        boolean ranged;
        /** 마지막으로 근접 공격이 맞은 시각 */
        long swung;
        /** 마지막으로 속성 검격이 나간 시각 */
        long slashed;
        int slashes;
        /** 룬 → 전투 중에 저절로 나가는 기술의 다음 시각. 전투가 끝나면 비움 */
        final Map<String, Long> due = new ConcurrentHashMap<>();
        /** 룬 → 공격한 횟수 */
        final Map<String, Integer> hits = new ConcurrentHashMap<>();
        final Deque<Blow> blows = new ArrayDeque<>();
        long reducedUntil;
        long stanceUntil;
        double soaked;
        int sneaks;
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final RuneService runes;
    private final RuneStatus status;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneBlood blood;
    private final NamespacedKey arrowKey;
    private final Map<UUID, Fighter> fighters = new ConcurrentHashMap<>();
    private final Map<UUID, Frost> frosts = new ConcurrentHashMap<>();
    /** 사람 → 기술 → 다시 쓸 수 있는 시각. 나갔다 들어와도 남음 */
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();

    public RuneCombat(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.runes = runes;
        this.status = new RuneStatus(plugin);
        this.force = new RuneForce(darkforest, runes, status::healing);
        this.fx = new RuneFx(darkforest, runes);
        this.blood = new RuneBlood(plugin, force, fx);
        this.arrowKey = new NamespacedKey(plugin, "rune_shot");
    }

    /** 함께 등록할 리스너 */
    public Listener statuses() { return status; }

    // ------------------------------------------------------------ 공통
    private boolean active() {
        if (!runes.enabled() || !runes.config().getBoolean("engrave.enabled", true)) return false;
        if (darkforest.gameService() != null && darkforest.gameService().paused()) return false;
        return !runes.config().getBoolean("combat.only-during-game", false) || darkforest.game().isRunning();
    }

    private Fighter fighter(Player player) { return fighters.computeIfAbsent(player.getUniqueId(), ignored -> new Fighter()); }

    /** 손에 든 무기의 룬. 없거나 새길 수 없는 무기면 null */
    private Rune held(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        Rune rune = runes.engravedRune(hand);
        return rune != null && runes.fits(rune, hand) ? rune : null;
    }

    /** 몸에 지닌 그 속성의 룬. 갑옷 네 부위와 손에 든 무기를 봄. 없으면 null */
    private Worn worn(Player player, String element) {
        List<Rune> pieces = new ArrayList<>(ARMOR_PIECES);
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            Rune rune = runes.engravedRune(piece);
            if (rune != null && rune.is(element) && runes.fits(rune, piece)) pieces.add(rune);
        }
        Rune hand = held(player);
        if (hand != null && hand.is(element)) pieces.add(hand);
        return pieces.isEmpty() ? null : new Worn(pieces);
    }

    /** @return 쉬는 중이 아니면 true. 그때부터 다시 쉼 */
    private boolean take(Player player, String id, long millis) {
        Map<String, Long> own = cooldowns.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        long now = System.currentTimeMillis();
        if (own.getOrDefault(id, 0L) > now) return false;
        own.put(id, now + millis);
        return true;
    }

    /** @return 이번이 every 번째 공격이면 true */
    private static boolean counted(Fighter fighter, String id, int every) {
        int hits = fighter.hits.merge(id, 1, Integer::sum);
        if (hits < Math.max(1, every)) return false;
        fighter.hits.remove(id);
        return true;
    }

    /** 전투가 끝난 뒤 처음 싸우는 것이면, 앞 전투에서 세던 시간과 공격 횟수를 모두 버리고 처음부터 셈 */
    private void engage(Fighter fighter, UUID foe, long now) {
        if (fighter.until < now) {
            fighter.due.clear();
            fighter.hits.clear();
            fighter.blows.clear();
            fighter.foes.clear();
        }
        fighter.until = now + Math.round(runes.config().getDouble("combat.combat-seconds", 5) * 1000);
        if (foe != null) fighter.foes.add(foe);
    }

    /** 싸우던 상대가 모두 죽으면 시간이 남았어도 전투가 끝남 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        blood.died(event.getEntity());
        UUID dead = event.getEntity().getUniqueId();
        Fighter own = fighters.get(dead);
        if (own != null) own.until = 0;
        if (runes.config().getBoolean("combat.end-with-last-enemy", true)) for (Fighter fighter : fighters.values()) if (fighter.foes.remove(dead) && fighter.foes.isEmpty()) fighter.until = 0;
    }

    // ------------------------------------------------------------ 공격
    /** 룬이 준 피해나 가시, 휩쓸기로는 발동하지 않음. 룬끼리 끝없이 이어지는 것을 막음 */
    private static boolean blow(DamageCause cause) { return cause == DamageCause.ENTITY_ATTACK || cause == DamageCause.PROJECTILE; }

    /** @return 공격에 쓴 무기의 룬. 화살은 쏠 때의 무기를 따름 */
    private Rune rune(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) return held(player);
        return event.getDamager() instanceof Projectile shot ? runes.book().rune(shot.getPersistentDataContainer().get(arrowKey, PersistentDataType.STRING)) : null;
    }

    private static Player attacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) return player;
        return event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player player ? player : null;
    }

    /** 서리가 쌓인 적에게 주는 피해. 다른 계산이 끝나기 전에 늘림 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFrostHit(EntityDamageByEntityEvent event) {
        Frost frost = blow(event.getCause()) ? frosts.get(event.getEntity().getUniqueId()) : null;
        if (frost == null || frost.stacks() == 0 || frost.until() < System.currentTimeMillis() || !active()) return;
        Rune rune = rune(event);
        if (rune != null && rune.is("frost")) event.setDamage(event.getDamage() * (1 + frost.stacks() * rune.number("stack-damage") / 100));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!blow(event.getCause()) || event.getFinalDamage() <= 0 || !(event.getEntity() instanceof LivingEntity target) || !active()) return;
        Player player = attacker(event);
        boolean shot = event.getDamager() instanceof Projectile;
        if (player != null && !shot) swing(player);
        if (player == null || !force.harmable(player, target)) return;
        if (!shot && !charged(player)) return;
        Rune rune = rune(event);
        double dealt = Math.min(event.getFinalDamage(), target.getHealth() + target.getAbsorptionAmount());
        // 쏜 사람은 다른 스레드에 있을 수 있음
        if (shot) Scheduler.runEntity(plugin, player, () -> struck(player, rune, target, true, dealt));
        else struck(player, rune, target, false, dealt);
    }

    /** 1초에 때릴 수 있는 횟수 */
    private static double rate(Player player) {
        AttributeInstance speed = player.getAttribute(Attribute.ATTACK_SPEED);
        return speed == null ? 4 : speed.getValue();
    }

    /** 공격 게이지가 찼는지. 피해 이벤트 때는 이미 게이지가 비워져 있어 마지막 공격부터 지난 시간으로 계산 */
    private boolean charged(Player player) {
        Fighter fighter = fighter(player);
        long now = System.currentTimeMillis();
        long passed = now - fighter.swung;
        fighter.swung = now;
        return passed * rate(player) / 10 >= runes.config().getDouble("combat.min-charge", 50);
    }

    private void struck(Player player, Rune rune, LivingEntity target, boolean shot, double dealt) {
        Fighter fighter = fighter(player);
        engage(fighter, target.getUniqueId(), System.currentTimeMillis());
        fighter.target = target;
        fighter.ranged = shot;
        Worn water = worn(player, "water");
        if (water != null) {
            water(player, fighter, water);
            timed(player, fighter, "water", water.top());
        }
        if (rune == null) return;
        switch (rune.element().id()) {
            case "flame" -> flame(player, rune, target);
            case "frost" -> frost(player, rune, target);
            case "thunder" -> thunder(player, fighter, rune, target);
            case "poison" -> poison(player, rune, target);
            case "wind" -> wind(player, fighter, rune, target, dealt);
            case "earth" -> earth(player, fighter, rune, target);
            case "blood" -> blood.struck(player, rune, target, dealt);
            default -> { } // 강철은 맞을 때, 물은 위에서 동작
        }
        if (!rune.is("water")) timed(player, fighter, rune.element().id(), rune);
    }

    /** 대상이 있는 스레드에서 실행 */
    private void on(LivingEntity target, Runnable action) { Scheduler.runEntity(plugin, target, () -> { if (!target.isDead()) action.run(); }); }

    // ------------------------------------------------------------ 속성 검격
    /** 적을 맞히지 않은 공격 */
    @EventHandler(priority = EventPriority.MONITOR) // 허공을 누른 이벤트는 처음부터 취소된 상태로 불림
    public void onSwing(PlayerInteractEvent event) {
        if (event.getAction() == Action.LEFT_CLICK_AIR && event.getHand() == EquipmentSlot.HAND && !status.held(event.getPlayer()) && active()) swing(event.getPlayer());
    }

    private void swing(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (runes.kind("bow", hand)) return; // 활은 쏠 때
        Rune rune = shown(held(player));
        // 무기에 보일 룬이 없으면 갑옷에 가장 많이 새긴 룬
        if (rune == null && runes.kind("weapon", hand) && runes.config().getBoolean("combat.slash.armor", true)) {
            int most = 0;
            for (String element : ARMOR) {
                Worn worn = worn(player, element);
                if (worn == null || worn.pieces().size() <= most || shown(worn.top()) == null) continue;
                most = worn.pieces().size();
                rune = worn.top();
            }
        }
        if (rune != null) slash(player, rune);
    }

    /** @return 검격이 나가는 등급이면 그대로, 아니면 null */
    private Rune shown(Rune rune) { return rune != null && runes.config().getStringList("combat.slash.grades").stream().anyMatch(grade -> grade.equalsIgnoreCase(rune.grade().key())) ? rune : null; }

    /** 휘두르거나 쏠 때마다 속성에 맞는 검격과 소리를 냄. 보여 주기만 하며 피해는 없음 */
    private void slash(Player player, Rune rune) {
        ConfigurationSection s = runes.config().getConfigurationSection("combat.slash");
        if (s == null || !s.getBoolean("enabled", true)) return;
        Fighter fighter = fighter(player);
        long now = System.currentTimeMillis();
        if ((now - fighter.slashed) * rate(player) / 10 < s.getDouble("min-charge", 50)) return; // 빠르게 눌러도 공격 속도만큼만
        fighter.slashed = now;
        // 번갈아 반대쪽으로 벰
        double roll = fighter.slashes++ % 2 == 0 ? -22 : 158;
        float scale = (float) Math.clamp(s.getDouble("size", 3.4), 0.5, 10);
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        fx.slash("slash_" + rune.element().id(), eye.clone().add(way.clone().multiply(1.1)).add(0, roll > 90 ? 0.4 : -0.4, 0), scale, roll);
        String particle = runes.config().getString("elements." + rune.element().id() + ".particle", "");
        for (int i = -3; i <= 3; i++) fx.particles(eye.clone().add(way.clone().rotateAroundY(i * 0.27).multiply(scale * 0.5)).add(0, -0.4 + i * (roll > 90 ? 0.1 : -0.1), 0), particle, 1, 0.05);
        fx.sound(eye, rune, "slash");
    }

    // ------------------------------------------------------------ 화염
    private void flame(Player player, Rune rune, LivingEntity target) {
        on(target, () -> {
            fx.burst("flame", RuneFx.middle(target), 1.3f);
            fx.particles(RuneFx.middle(target), "flame", 6, 0.3);
            status.loop(target, "flame", 20, rune.ticks("duration"), enemy -> {
                force.damage(player, enemy, rune.number("damage"), rune.flag("true-damage"));
                fx.rise("flame", enemy.getLocation(), (float) enemy.getWidth() * 2.4f, (float) enemy.getHeight() * 1.1f);
                fx.particles(RuneFx.middle(enemy), "flame", 6, 0.3);
                fx.particles(RuneFx.middle(enemy), "smoke", 4, 0.25);
            });
        });
    }

    /** 앞을 빠르게 여러 번 벰. 멀리서 쏘는 중이면 그 적을 벰 */
    private void flameStrike(Player player, Fighter fighter, Rune rune) {
        int hits = Math.clamp(rune.whole("strike-hits"), 1, 20);
        int gap = Math.max(1, rune.ticks("strike-time") / hits);
        for (int i = 0; i < hits; i++) {
            int at = i;
            Scheduler.runPlayerLater(plugin, player, () -> { if (!player.isDead()) flameSlash(player, fighter, rune, at); }, 1L + (long) i * gap);
        }
    }

    private void flameSlash(Player player, Fighter fighter, Rune rune, int at) {
        double range = Math.max(1, rune.number("strike-range"));
        // 번갈아 비스듬히 베는 각도
        double roll = new double[] {-28, 152, 24, 205, 4}[at % 5];
        Location eye = player.getEyeLocation();
        Vector way = eye.getDirection();
        LivingEntity target = fighter.target;
        boolean far = fighter.ranged && target != null && target.isValid() && target.getWorld() == player.getWorld() && target.getLocation().distanceSquared(player.getLocation()) > range * range;
        Set<LivingEntity> hit = new LinkedHashSet<>();
        // 뒤집어 벨 때는 눈높이 위에 두어야 옆면만 보이지 않음
        Location shown = eye.clone().add(way.clone().multiply(1.1)).add(0, Math.cos(Math.toRadians(roll)) < 0 ? 0.45 : -0.45, 0);
        if (far) {
            hit.add(target);
            shown = RuneFx.middle(target);
            shown.setDirection(way);
        } else for (LivingEntity enemy : force.enemies(player, player.getLocation(), range)) {
            Vector to = RuneFx.middle(enemy).subtract(eye).toVector().setY(0);
            if (to.lengthSquared() < 1 || to.normalize().dot(way.clone().setY(0).normalize()) > 0.25) hit.add(enemy);
        }
        fx.slash("slash_flame", shown, (float) (range * 0.95), roll);
        double side = Math.toRadians(roll);
        for (int i = -4; i <= 4; i++) { // 검기를 따라 흩날리는 불꽃
            double angle = i * 0.24;
            Vector ember = way.clone().rotateAroundY(angle).multiply(range * 0.55).add(new Vector(0, Math.sin(side) * i * 0.12, 0));
            fx.particles((far ? shown : eye).clone().add(far ? ember.multiply(0.5) : ember).add(0, -0.4, 0), "flame", 2, 0.08);
        }
        fx.sound(shown, rune, "strike", at * 0.12f);
        for (LivingEntity enemy : hit) force.damage(player, enemy, rune.number("strike-damage"), true, burnt -> fx.particles(RuneFx.middle(burnt), "lava", 2, 0.2));
    }

    // ------------------------------------------------------------ 서리
    private void frost(Player player, Rune rune, LivingEntity target) {
        on(target, () -> {
            int ticks = rune.ticks("duration");
            status.change(target, Attribute.MOVEMENT_SPEED, "frost_speed", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("slow")) / 100, ticks);
            if (rune.has("attack-slow")) status.change(target, Attribute.ATTACK_SPEED, "frost_attack", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("attack-slow")) / 100, ticks);
            fx.burst("frost", RuneFx.middle(target), 1.2f);
            fx.particles(RuneFx.middle(target), "snowflake", 8, 0.35);
            if (!rune.has("stacks")) return;
            long now = System.currentTimeMillis();
            Frost before = frosts.get(target.getUniqueId());
            if (before != null && before.immune() > now) return;
            int stacks = (before == null || before.until() < now ? 0 : before.stacks()) + 1;
            if (stacks < rune.whole("stacks")) {
                frosts.put(target.getUniqueId(), new Frost(stacks, now + rune.millis("stack-keep"), 0));
                target.setFreezeTicks(Math.max(target.getFreezeTicks(), (int) (target.getMaxFreezeTicks() * 0.9 * stacks / Math.max(1, rune.whole("stacks"))))); // 화면 가장자리가 점점 얼어붙음
                return;
            }
            int freeze = rune.ticks("freeze");
            frosts.put(target.getUniqueId(), new Frost(0, 0, now + rune.millis("freeze") + rune.millis("immune")));
            status.hold(target, freeze);
            status.change(target, Attribute.KNOCKBACK_RESISTANCE, "frozen", Operation.ADD_NUMBER, 1, freeze);
            target.setVelocity(new Vector(0, Math.min(0, target.getVelocity().getY()), 0));
            fx.ice(target, freeze);
            fx.burst("frost", RuneFx.middle(target), (float) Math.max(2.4, target.getHeight() * 1.5));
            fx.particles(RuneFx.middle(target), "snowflake", 50, 0.7);
            fx.sound(target.getLocation(), rune, "freeze");
            Scheduler.runEntityLater(plugin, target, () -> { // 얼음이 깨짐
                fx.debris(RuneFx.middle(target), Material.ICE, 50, 0.4);
                fx.sound(target.getLocation(), rune, "thaw");
            }, Math.max(1, freeze));
        });
    }

    // ------------------------------------------------------------ 전기
    private void thunder(Player player, Fighter fighter, Rune rune, LivingEntity target) {
        force.damage(player, target, rune.number("damage"), false);
        boolean storm = rune.has("strikes") && counted(fighter, "thunder", rune.whole("strike-every"));
        on(target, () -> {
            fx.particles(RuneFx.middle(target), "electric_spark", 16, 0.4);
            fx.burst("thunder", RuneFx.middle(target), 1.5f);
            fx.sound(target.getLocation(), rune, "hit");
            if (rune.has("stun")) status.hold(target, rune.ticks("stun"));
        });
        if (storm) for (int i = 0; i < Math.clamp(rune.whole("strikes"), 1, 20); i++) {
            Scheduler.runEntityLater(plugin, target, () -> {
                if (target.isDead()) return;
                if (rune.flag("vanilla-lightning")) target.getWorld().strikeLightningEffect(target.getLocation());
                fx.rise("bolt", target.getLocation(), 3.2f, 7f);
                fx.burst("thunder", RuneFx.middle(target), 2.4f);
                for (double up = 0; up < 6; up += 0.4) fx.particles(target.getLocation().add(0, up, 0), "electric_spark", 2, 0.12);
                fx.sound(target.getLocation(), rune, "strike");
                force.damage(player, target, rune.number("strike-damage"), true);
            }, 2L + i * 3L);
        }
    }

    // ------------------------------------------------------------ 독
    private void poison(Player player, Rune rune, LivingEntity target) {
        on(target, () -> {
            RuneStatus.Loop venom = envenom(player, rune, target, 1);
            fx.burst("poison", RuneFx.middle(target), 1.2f);
            if (!rune.has("burst-damage") || venom.stacks < rune.whole("stacks") || !take(player, "poison:" + target.getUniqueId(), rune.millis("burst-every"))) return;
            status.stop(target, "poison");
            fx.burst("poison", RuneFx.middle(target), 3f);
            fx.sound(target.getLocation(), rune, "burst");
            force.damage(player, target, rune.number("burst-damage"), true);
            for (LivingEntity enemy : force.enemies(player, target.getLocation(), rune.number("burst-radius"))) if (enemy != target) on(enemy, () -> {
                envenom(player, rune, enemy, rune.whole("spread"));
                fx.burst("poison", RuneFx.middle(enemy), 2f);
                fx.dust(RuneFx.middle(enemy), VENOM, 1.2f, 10, 0.4);
            });
        });
    }

    private RuneStatus.Loop envenom(Player player, Rune rune, LivingEntity target, int stacks) {
        RuneStatus.Loop before = status.running(target, "poison");
        int had = before == null ? 0 : before.stacks;
        RuneStatus.Loop[] own = new RuneStatus.Loop[1];
        RuneStatus.Loop venom = own[0] = status.loop(target, "poison", 20, rune.ticks("duration"), enemy -> {
            force.damage(player, enemy, rune.number("damage") * own[0].stacks, true);
            fx.burst("poison", RuneFx.middle(enemy), 1f);
            fx.dust(RuneFx.middle(enemy), VENOM, 1f, 4, 0.3);
        });
        venom.stacks = Math.max(had, Math.min(rune.whole("stacks"), had + stacks));
        if (rune.has("heal-cut")) status.cutHealing(target, rune.number("heal-cut"), rune.ticks("duration"));
        return venom;
    }

    // ------------------------------------------------------------ 바람
    private void wind(Player player, Fighter fighter, Rune rune, LivingEntity target, double dealt) {
        int ticks = rune.ticks("duration");
        status.change(player, Attribute.ATTACK_SPEED, "wind_attack", Operation.ADD_SCALAR, rune.number("attack-speed") / 100, ticks);
        if (rune.has("speed")) status.change(player, Attribute.MOVEMENT_SPEED, "wind_speed", Operation.ADD_SCALAR, rune.number("speed") / 100, ticks);
        fx.particles(player.getLocation().add(0, 0.3, 0), "cloud", 3, 0.2);
        if (!rune.has("rush-speed")) return;
        long now = System.currentTimeMillis();
        fighter.blows.addLast(new Blow(target.getUniqueId(), now, dealt));
        while (!fighter.blows.isEmpty() && fighter.blows.getFirst().at() < now - rune.millis("rush-window")) fighter.blows.removeFirst();
        double total = fighter.blows.stream().filter(blow -> blow.target().equals(target.getUniqueId())).mapToDouble(Blow::damage).sum();
        AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || total < max.getValue() * rune.number("rush-percent") / 100 || !take(player, "wind-rush", rune.millis("rush-every"))) return;
        fighter.blows.clear();
        status.change(player, Attribute.MOVEMENT_SPEED, "wind_rush", Operation.ADD_SCALAR, rune.number("rush-speed") / 100, rune.ticks("rush-duration"));
        fx.ground("gust", player.getLocation(), 3.4f);
        fx.ring(player.getLocation(), 1.2, "cloud");
        fx.sound(player.getLocation(), rune, "rush");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        Fighter fighter = fighter(player);
        int sneak = ++fighter.sneaks; // 뗐다가 다시 누르면 처음부터
        Rune rune = event.isSneaking() && active() ? held(player) : null;
        if (rune == null) return;
        // 계속 웅크린 채 같은 룬을 들고 있는 동안만 그 룬을 돌려줌
        Supplier<Rune> focused = () -> {
            Rune now = held(player);
            return fighter.sneaks == sneak && player.isSneaking() && !player.isDead() && !player.isInsideVehicle() && !status.held(player) && active() && now != null && now.id().equals(rune.id()) ? now : null;
        };
        boolean blink = rune.is("wind") && rune.has("blink-distance");
        if (!blink && !(rune.is("blood") && rune.has("focus-reduce"))) return;
        Scheduler.runPlayerLater(plugin, player, () -> {
            Rune now = focused.get();
            if (now == null) return;
            if (blink) blink(player, now);
            else blood.focus(player, now, focused);
        }, Math.max(1, rune.ticks(blink ? "blink-charge" : "focus-charge")));
    }

    /** 바라보는 쪽으로 순간이동. 벽을 지나지 않고, 설 수 있는 곳까지만 감 */
    private void blink(Player player, Rune rune) {
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        double rate = speed == null || speed.getBaseValue() <= 0 ? 1 : speed.getValue() / speed.getBaseValue();
        double distance = Math.min(rune.number("blink-max"), rune.number("blink-distance") * rate);
        Location eye = player.getEyeLocation(), to = null;
        Vector way = eye.getDirection();
        RayTraceResult wall = player.getWorld().rayTraceBlocks(eye, way, distance, FluidCollisionMode.NEVER, true);
        double reach = wall == null ? distance : wall.getHitPosition().distance(eye.toVector()) - 0.4;
        double feet = player.getEyeHeight();
        for (double at = reach; at >= 1.5 && to == null; at -= 0.5) { // 끝에서부터 설 수 있는 곳을 찾음
            Location spot = eye.clone().add(way.clone().multiply(at)).subtract(0, feet, 0);
            for (double up = 0; up <= 1.01 && to == null; up += 0.5) if (roomy(spot.clone().add(0, up, 0))) to = spot.clone().add(0, up, 0);
        }
        if (to == null || !player.getWorld().getWorldBorder().isInside(to) || !take(player, "wind-blink", rune.millis("blink-every"))) return;
        Location from = player.getLocation(), goal = to;
        fx.slash("slash_wind", eye.clone().add(way).add(0, -0.6, 0), 2.6f, 0);
        for (double at = 0; at < from.distance(goal); at += 0.6) fx.particles(from.clone().add(way.clone().multiply(at)).add(0, 1, 0), "cloud", 2, 0.12);
        fx.ground("gust", from, 2.6f);
        fx.sound(from, rune, "blink");
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, goal);
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.ground("gust", player.getLocation(), 3f);
            fx.particles(player.getLocation().add(0, 1, 0), "cloud", 16, 0.4);
        }, 2);
    }

    /** 몸이 들어갈 자리인지. 네 모서리와 발, 허리, 머리를 확인 */
    private static boolean roomy(Location at) {
        for (double x : new double[] {-0.3, 0.3}) for (double z : new double[] {-0.3, 0.3}) for (double y : new double[] {0.05, 0.9, 1.75}) {
            Block block = at.clone().add(x, y, z).getBlock();
            if (!block.isPassable() || block.getType() == Material.LAVA) return false;
        }
        return true;
    }

    // ------------------------------------------------------------ 대지
    private void earth(Player player, Fighter fighter, Rune rune, LivingEntity target) {
        boolean spike = rune.has("spike-damage") && counted(fighter, "earth", rune.whole("spike-every"));
        on(target, () -> {
            status.change(target, Attribute.ARMOR, "earth_armor", Operation.MULTIPLY_SCALAR_1, -Math.min(100, rune.number("break")) / 100, rune.ticks("duration"));
            fx.dust(RuneFx.middle(target), AMBER, 1.1f, 6, 0.3);
            if (!spike) return;
            Location ground = target.getLocation();
            fx.rise("earth", ground, 2.4f, 2.4f);
            fx.ground("quake", ground, 2.6f);
            fx.debris(ground, Material.STONE, 25, 0.5);
            fx.sound(ground, rune, "spike");
            force.damage(player, target, rune.number("spike-damage"), false, enemy -> force.push(enemy, enemy.getLocation(), 0, rune.number("spike-lift")));
        });
    }

    private void quake(Player player, Rune rune) {
        Location at = player.getLocation();
        double radius = rune.number("quake-radius");
        fx.ground("quake", at, (float) radius * 2);
        for (int ring = 1; ring <= 3; ring++) {
            double reach = radius * ring / 3;
            for (int i = 0; i < 10 * ring; i++) {
                double angle = Math.PI * 2 * i / (10 * ring);
                Location spot = at.clone().add(Math.cos(angle) * reach, 0.1, Math.sin(angle) * reach);
                Material ground = spot.getBlock().getRelative(BlockFace.DOWN).getType();
                fx.debris(spot, ground.isSolid() ? ground : Material.STONE, 4, 0.15);
            }
        }
        for (int i = 0; i < 5; i++) {
            double angle = Math.PI * 2 * i / 5;
            fx.rise("earth", at.clone().add(Math.cos(angle) * radius * 0.55, 0, Math.sin(angle) * radius * 0.55), 2f, 2f);
        }
        fx.sound(at, rune, "quake");
        for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("quake-damage"), true, hit -> status.root(hit, rune.ticks("quake-root")));
    }

    // ------------------------------------------------------------ 물
    /** 갑옷에 새기는 룬이라 수치는 새긴 부위만큼 더해짐 */
    private void water(Player player, Fighter fighter, Worn worn) {
        Rune rune = worn.top();
        double heal = worn.sum("heal");
        status.loop(player, "water", 20, rune.ticks("duration"), self -> {
            force.heal(self, heal);
            fx.ground("splash", self.getLocation(), 1.6f);
            fx.particles(self.getLocation().add(0, 1, 0), "splash", 6, 0.35);
        });
        if (!rune.has("shield") || !counted(fighter, "water", rune.whole("wash-every"))) return;
        force.wash(player);
        force.absorb(player, worn.sum("shield"), rune.ticks("shield-time"));
        fx.burst("splash", player.getLocation().add(0, 1, 0), 2.2f);
        fx.particles(player.getLocation().add(0, 1, 0), "falling_water", 20, 0.4);
        fx.sound(player.getLocation(), rune, "wash");
    }

    /** 바라보는 방향으로 나아가는 파도. 같은 적은 한 번만 맞음 */
    private void wave(Player player, Worn worn) {
        Rune rune = worn.top();
        double damage = worn.sum("wave-damage"), push = worn.sum("wave-push"), slow = worn.sum("wave-slow"), heal = worn.sum("wave-heal");
        Location from = player.getLocation();
        Vector way = from.getDirection().setY(0);
        if (way.lengthSquared() < 0.01) return;
        way.normalize();
        from.setDirection(way);
        fx.sound(from, rune, "wave");
        Set<UUID> done = ConcurrentHashMap.newKeySet();
        int steps = Math.clamp((int) Math.ceil(rune.number("wave-length") / 2), 1, 10);
        for (int i = 0; i < steps; i++) {
            Location at = from.clone().add(way.clone().multiply(1.5 + i * 2));
            Scheduler.runPlayerLater(plugin, player, () -> {
                if (player.isDead() || player.getWorld() != at.getWorld()) return;
                fx.wall("wave", at, 5f, 2.8f);
                fx.particles(at.clone().add(0, 0.5, 0), "splash", 30, 0.9);
                for (LivingEntity enemy : force.enemies(player, at, 2.2)) if (done.add(enemy.getUniqueId())) force.damage(player, enemy, damage, true, hit -> {
                    force.push(hit, from, push, 0.15);
                    status.change(hit, Attribute.MOVEMENT_SPEED, "water_slow", Operation.MULTIPLY_SCALAR_1, -Math.min(100, slow) / 100, rune.ticks("wave-slow-time"));
                    Scheduler.runEntity(plugin, player, () -> force.heal(player, heal));
                });
            }, 1L + i * 3L);
        }
    }

    // ------------------------------------------------------------ 강철
    /** 고정 피해는 방어구, 보호 인챈트, 저항을 무시함 */
    @SuppressWarnings("deprecation") // 줄어든 몫을 하나씩 지우는 다른 방법이 없음
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPure(EntityDamageByEntityEvent event) {
        if (!force.pure()) return;
        for (var part : List.of(EntityDamageEvent.DamageModifier.ARMOR, EntityDamageEvent.DamageModifier.RESISTANCE, EntityDamageEvent.DamageModifier.MAGIC)) if (event.isApplicable(part)) event.setDamage(part, 0);
    }

    private static boolean absolute(DamageCause cause) { return cause == DamageCause.VOID || cause == DamageCause.KILL || cause == DamageCause.SUICIDE; }

    /** 강철은 갑옷에 새기는 룬이라 수치는 새긴 부위만큼 더해짐 */
    private Worn steel(EntityDamageEvent event) {
        return event.getEntity() instanceof Player player && !absolute(event.getCause()) && active() ? worn(player, "steel") : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGuard(EntityDamageEvent event) {
        if (force.pure() || absolute(event.getCause()) || !(event.getEntity() instanceof Player player)) return;
        double focus = blood.reduce(player); // 정신집중하는 동안
        if (focus > 0) event.setDamage(event.getDamage() * (1 - Math.min(100, focus) / 100));
        Worn rune = steel(event);
        if (rune == null) return;
        Fighter fighter = fighter(player);
        long now = System.currentTimeMillis();
        if (event instanceof EntityDamageByEntityEvent by && blow(event.getCause()) && rune.has("block") && ThreadLocalRandom.current().nextDouble(100) < rune.sum("block")) {
            event.setCancelled(true);
            Location at = player.getLocation().add(0, player.getHeight() * 0.6, 0);
            Vector way = by.getDamager().getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            if (way.lengthSquared() > 0.01) at.add(way.normalize().multiply(0.8)); // 때린 쪽을 막음
            fx.burst("steel", at, 1.7f);
            fx.particles(at, "crit", 12, 0.3);
            fx.sound(at, rune.top(), "block");
            tempered(player, fighter, rune, now, 0);
            return;
        }
        double less = fighter.stanceUntil > now ? rune.sum("stance-reduce") : fighter.reducedUntil > now ? rune.sum("reduce") : 0;
        if (less > 0) event.setDamage(event.getDamage() * (1 - Math.min(100, less) / 100));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getFinalDamage() <= 0) return;
        long now = System.currentTimeMillis();
        Fighter fighter = fighter(player);
        if (event instanceof EntityDamageByEntityEvent by) engage(fighter, (by.getDamager() instanceof Projectile shot && shot.getShooter() instanceof LivingEntity shooter ? shooter : by.getDamager()).getUniqueId(), now);
        Worn rune = steel(event);
        if (rune != null) tempered(player, fighter, rune, now, event.getFinalDamage());
    }

    /** 맞을 때마다 단단해짐 */
    private void tempered(Player player, Fighter fighter, Worn worn, long now, double taken) {
        Rune rune = worn.top();
        fighter.reducedUntil = now + rune.millis("duration");
        if (fighter.stanceUntil > now) {
            fighter.soaked += taken;
            return;
        }
        if (!rune.has("stance-hits") || cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault("steel", 0L) > now || !counted(fighter, "steel", rune.whole("stance-hits"))) return;
        take(player, "steel", rune.millis("stance-time") + rune.millis("stance-every"));
        int ticks = rune.ticks("stance-time");
        fighter.stanceUntil = now + rune.millis("stance-time");
        fighter.soaked = 0;
        status.change(player, Attribute.KNOCKBACK_RESISTANCE, "steel_stance", Operation.ADD_NUMBER, Math.min(1, worn.pieces().size() / (double) ARMOR_PIECES), ticks);
        fx.burst("steel", player.getLocation().add(0, 1.1, 0), 3f);
        fx.sound(player.getLocation(), rune, "stance");
        double share = worn.sum("stance-return"), most = worn.sum("stance-max");
        Scheduler.runPlayerLater(plugin, player, () -> {
            double back = Math.min(most, fighter.soaked * share / 100);
            if (player.isDead() || back <= 0) return;
            fx.ring(player.getLocation(), rune.number("stance-radius"), "crit");
            fx.sound(player.getLocation(), rune, "return");
            for (LivingEntity enemy : force.enemies(player, player.getLocation(), rune.number("stance-radius"))) force.damage(player, enemy, back, true, hit -> force.push(hit, player.getLocation(), 0.5, 0.2));
        }, Math.max(1, ticks));
    }

    // ------------------------------------------------------------ 전투 중에 저절로 나가는 기술
    private void timed(Player player, Fighter fighter, String element, Rune rune) {
        String every = switch (element) {
            case "flame" -> "strike-every";
            case "earth" -> "quake-every";
            case "water" -> "wave-every";
            default -> null;
        };
        if (every == null || !rune.has(every)) return;
        long now = System.currentTimeMillis();
        Long due = fighter.due.putIfAbsent(element, now + rune.millis(every)); // 전투를 시작하고 그만큼 지나야 처음 나감
        if (due == null || due > now || !near(player, fighter, rune)) return;
        fighter.due.put(element, now + rune.millis(every));
        switch (element) {
            case "flame" -> flameStrike(player, fighter, rune);
            case "earth" -> quake(player, rune);
            default -> {
                Worn water = worn(player, "water");
                if (water != null) wave(player, water);
            }
        }
    }

    /** 허공에 쓰지 않도록 맞을 만한 적이 있을 때까지 기다림 */
    private boolean near(Player player, Fighter fighter, Rune rune) {
        double range = switch (rune.element().id()) {
            case "flame" -> rune.number("strike-range");
            case "earth" -> rune.number("quake-radius");
            default -> rune.number("wave-length");
        };
        if (rune.is("flame") && fighter.ranged && fighter.target != null && fighter.target.isValid() && force.harmable(player, fighter.target)) return true;
        return !force.enemies(player, player.getLocation(), range).isEmpty();
    }

    /** 0.5초마다 호출 */
    public void tick() {
        long now = System.currentTimeMillis();
        cooldowns.values().forEach(own -> own.values().removeIf(until -> until < now));
        cooldowns.values().removeIf(Map::isEmpty);
        frosts.values().removeIf(frost -> frost.until() < now && frost.immune() < now);
        status.prune();
        blood.prune();
        if (!active()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Fighter fighter = fighters.get(player.getUniqueId());
            if (fighter == null || fighter.until < now) continue;
            Scheduler.runEntity(plugin, player, () -> {
                if (player.isDead() || status.held(player)) return;
                Rune rune = held(player);
                Worn water = worn(player, "water");
                if (rune != null && !rune.is("water")) timed(player, fighter, rune.element().id(), rune);
                if (water != null) timed(player, fighter, "water", water.top());
            });
        }
    }

    // ------------------------------------------------------------ 화살과 삼지창
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getProjectile() instanceof Projectile shot)) return;
        tag(shot, event.getBow());
        Rune rune = shown(runes.engravedRune(event.getBow()));
        if (rune != null && runes.fits(rune, event.getBow()) && active() && runes.config().getBoolean("combat.slash.bow", true)) slash(player, rune);
    }

    @SuppressWarnings("removal") // Spigot에는 아직 새 이름이 없음
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onThrow(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof Trident trident && trident.getShooter() instanceof Player) tag(trident, trident.getItem());
    }

    /** 쏜 뒤에 무기를 바꿔도 쏠 때의 룬을 씀 */
    private void tag(Projectile shot, ItemStack weapon) {
        Rune rune = runes.engravedRune(weapon);
        if (rune != null && runes.fits(rune, weapon)) shot.getPersistentDataContainer().set(arrowKey, PersistentDataType.STRING, rune.id());
    }

    // ------------------------------------------------------------ 정리
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        fighters.remove(event.getPlayer().getUniqueId());
        blood.quit(event.getPlayer());
    }

    public void shutdown() {
        blood.shutdown();
        status.shutdown();
    }
}
