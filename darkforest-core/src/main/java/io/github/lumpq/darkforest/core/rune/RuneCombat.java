package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.ItemUtil;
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
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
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
import org.bukkit.event.entity.ProjectileHitEvent;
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
    private static final List<String> ARMOR = List.of("steel", "water", "soul", "creation", "order", "life");
    /** 웅크려 정신집중하면 나가는 기술: 속성 → 있어야 할 값, 웅크리는 시간 */
    private static final Map<String, List<String>> FOCUS = Map.ofEntries(Map.entry("void", List.of("blink-distance", "blink-charge")), Map.entry("blood", List.of("focus-reduce", "focus-charge")),
            Map.entry("light", List.of("ray-damage", "ray-charge")), Map.entry("dark", List.of("step-range", "step-charge")), Map.entry("gravity", List.of("slam-damage", "slam-charge")),
            Map.entry("space", List.of("gate-damage", "gate-charge")), Map.entry("destruction", List.of("doom-damage", "doom-charge")), Map.entry("war", List.of("charge-damage", "charge-time")),
            Map.entry("devour", List.of("maw-damage", "maw-charge")), Map.entry("time", List.of("rewind-heal", "rewind-charge")), Map.entry("chaos", List.of("swap-damage", "swap-charge")),
            Map.entry("fate", List.of("scale-win", "scale-charge")));
    /** 갑옷을 모두 새기고 웅크리면 펼치는 영역: 속성 → 있어야 할 값, 웅크리는 시간 */
    private static final Map<String, List<String>> REALMS = Map.of("creation", List.of("realm-heal", "realm-charge"), "order", List.of("court-weaken", "court-charge"), "life", List.of("tree-heal", "tree-charge"));
    /** 전투 중에 저절로 나가는 기술: 속성 → 간격 */
    private static final Map<String, String> TIMED = Map.of("flame", "strike-every", "earth", "quake-every", "gravity", "field-every", "water", "wave-every",
            "space", "distort-every", "destruction", "wreck-every", "war", "cry-every", "devour", "feed-every", "time", "zone-every", "chaos", "world-every");
    private static final int VENOM = 0x86d828, AMBER = 0xd89a4a;

    /** 짧은 시간에 입힌 피해 */
    private record Blow(UUID target, long at, double damage) {}
    /** 적에게 쌓인 서리. immune 은 다시 쌓일 수 있는 시각 */
    private record Frost(int stacks, long until, long immune) {}
    /** 대지의 균열이 새겨져 공격을 더 아프게 받는 적 */
    private record Wound(double percent, long until) {}

    /** 한 사람의 전투 상태. 그 사람이 있는 스레드에서만 고침 */
    private static final class Fighter {
        final UUID id;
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
        /** 기술 → 공격한 횟수. 느린 무기의 한 번은 여러 번으로 셈 */
        final Map<String, Double> hits = new ConcurrentHashMap<>();
        /** 기술 → 다시 나갈 수 있는 시각. 전투가 끝나도 남음 */
        final Map<String, Long> rested = new ConcurrentHashMap<>();
        final Deque<Blow> blows = new ArrayDeque<>();
        long reducedUntil;
        long stanceUntil;
        double soaked;
        int sneaks;

        Fighter(UUID id) { this.id = id; }
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final RuneService runes;
    private final RuneStatus status;
    private final RuneForce force;
    private final RuneFx fx;
    private final RuneBadges badges;
    private final RuneBlood blood;
    private final RuneRare rare;
    private final RuneEpic epic;
    private final RuneMight might;
    private final RuneReality reality;
    private final RuneLaw law;
    private final NamespacedKey arrowKey;
    private final Map<UUID, Fighter> fighters = new ConcurrentHashMap<>();
    private final Map<UUID, Frost> frosts = new ConcurrentHashMap<>();
    private final Map<UUID, Wound> wounds = new ConcurrentHashMap<>();
    /** 날아가는 화살 → 궤적을 마지막으로 그린 자리 */
    private final Map<UUID, Location> trails = new ConcurrentHashMap<>();
    /** 사람 → 기술 → 다시 쓸 수 있는 시각. 나갔다 들어와도 남음 */
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();

    public RuneCombat(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.runes = runes;
        this.status = new RuneStatus(plugin);
        this.badges = new RuneBadges(darkforest, runes);
        this.force = new RuneForce(darkforest, runes, status::healing, (caster, other) -> facing(caster, other) || facing(other, caster));
        this.fx = new RuneFx(darkforest, runes);
        this.blood = new RuneBlood(plugin, force, fx, badges);
        this.rare = new RuneRare(plugin, this, force, fx, status, badges);
        this.epic = new RuneEpic(plugin, this, force, fx, status, badges);
        this.might = new RuneMight(plugin, this, force, fx, status, badges, epic);
        this.reality = new RuneReality(plugin, this, force, fx, status, badges, rare);
        this.law = new RuneLaw(plugin, this, force, fx, status, badges);
        this.arrowKey = new NamespacedKey(plugin, "rune_shot");
    }

    RuneForce force() { return force; }
    RuneStatus status() { return status; }

    /** 함께 등록할 리스너 */
    public Listener statuses() { return status; }
    public RuneBadges badges() { return badges; }

    /** @return 전투가 끝나기까지 남은 시간(밀리초). 싸우고 있지 않으면 0 */
    public long fighting(Player player) {
        Fighter fighter = fighters.get(player.getUniqueId());
        return fighter == null || !active() ? 0 : Math.max(0, fighter.until - System.currentTimeMillis());
    }

    private boolean facing(Player player, Player other) {
        Fighter fighter = fighters.get(player.getUniqueId());
        return fighter != null && fighter.until >= System.currentTimeMillis() && fighter.foes.contains(other.getUniqueId());
    }

    // ------------------------------------------------------------ 공통
    private boolean active() {
        if (!runes.enabled() || !runes.config().getBoolean("engrave.enabled", true)) return false;
        if (darkforest.gameService() != null && darkforest.gameService().paused()) return false;
        return !runes.config().getBoolean("combat.only-during-game", false) || darkforest.game().isRunning();
    }

    private Fighter fighter(Player player) { return fighters.computeIfAbsent(player.getUniqueId(), Fighter::new); }

    /** 손에 든 무기의 룬. 없거나 새길 수 없는 무기거나 봉인되었으면 null */
    private Rune held(Player player) {
        if (status.sealed(player)) return null;
        ItemStack hand = player.getInventory().getItemInMainHand();
        Rune rune = runes.engravedRune(hand);
        return rune != null && runes.fits(rune, hand) ? rune : null;
    }

    /** 몸에 지닌 그 속성의 룬. 갑옷 네 부위와 손에 든 무기를 봄. 없으면 null */
    Worn worn(Player player, String element) {
        if (status.sealed(player)) return null;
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
    boolean take(Player player, String id, long millis) {
        Map<String, Long> own = cooldowns.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>());
        long now = System.currentTimeMillis();
        if (own.getOrDefault(id, 0L) > now) return false;
        own.put(id, now + millis);
        return true;
    }

    /**
     * &lt;skill&gt;-every 번째 공격인지 셈. 아직 쉬는 중(&lt;skill&gt;-wait)이면 센 횟수를 들고 있다가 쉬고 난 첫 공격에 나감
     *
     * @param weight 이번 공격을 몇 번으로 칠지
     */
    private static boolean counted(Fighter fighter, Rune rune, String skill, double weight) {
        String id = rune.element().id() + "-" + skill;
        double hits = fighter.hits.merge(id, weight, Double::sum);
        long now = System.currentTimeMillis();
        if (hits < Math.max(1, rune.times(skill)) - 1e-6 || fighter.rested.getOrDefault(id, 0L) > now) return false;
        fighter.hits.remove(id);
        fighter.rested.put(id, now + rune.millis(skill + "-wait"));
        return true;
    }

    /** 느린 무기도 검과 비슷한 간격으로 발동하도록 한 번의 공격을 몇 번으로 칠지 */
    private double weight(ItemStack weapon) {
        var rule = ItemUtil.isEmpty(weapon) ? null : darkforest.enhanceEngine().ruleOf(weapon);
        return rule == null ? 1 : Math.clamp(runes.config().getDouble("combat.hit-weight." + rule.name(), 1), 0.1, 10);
    }

    /** 전투가 끝난 뒤 처음 싸우는 것이면, 앞 전투에서 세던 시간과 공격 횟수를 모두 버리고 처음부터 셈 */
    private void engage(Fighter fighter, UUID foe, long now) {
        if (fighter.until < now) {
            fighter.due.clear();
            fighter.hits.clear();
            fighter.blows.clear();
            fighter.foes.clear();
            might.calm(fighter.id);
            reality.calm(fighter.id);
        }
        fighter.until = now + Math.round(runes.config().getDouble("combat.combat-seconds", 5) * 1000);
        if (foe != null) fighter.foes.add(foe);
    }

    /** 싸우던 상대가 모두 죽으면 시간이 남았어도 전투가 끝남 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        badges.clear(event.getEntity().getUniqueId());
        blood.died(event.getEntity());
        rare.died(event.getEntity());
        might.died(event.getEntity());
        reality.died(event.getEntity());
        law.died(event.getEntity());
        Player killer = event.getEntity().getKiller();
        if (killer != null && killer != event.getEntity() && (event.getEntity() instanceof Enemy || event.getEntity() instanceof Player) && active()) {
            Location from = RuneFx.middle(event.getEntity());
            Scheduler.runEntity(plugin, killer, () -> {
                Worn soul = worn(killer, "soul");
                if (soul != null) rare.reap(killer, soul, from);
                darkforest.runes().kill(killer, event.getEntity(), id -> worn(killer, id));
            });
        }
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
        return event.getDamager() instanceof Projectile shot && !(shot.getShooter() instanceof Player shooter && status.sealed(shooter)) ? runes.book().rune(shot.getPersistentDataContainer().get(arrowKey, PersistentDataType.STRING)) : null;
    }

    /** 노란 체력이 대신 받은 몫까지 더한 피해. 보호막이 모두 받아 냈어도 맞은 것으로 봄. 방패로 막았으면 0 */
    @SuppressWarnings("deprecation") // 노란 체력이 받은 몫을 알아낼 다른 방법이 없음
    private static double landed(EntityDamageEvent event) {
        return event.getFinalDamage() - (event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION) ? event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION) : 0);
    }

    private static Player attacker(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player) return player;
        return event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player player ? player : null;
    }

    /** @return 화살이면 쏜 엔티티 */
    private static LivingEntity source(EntityDamageByEntityEvent event) {
        Entity source = event.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        return source instanceof LivingEntity living ? living : null;
    }

    /** 매혹되었거나 불운한 적의 공격은 없던 일이 되고, 약해진 적의 공격은 줄어듦 */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onWeakened(EntityDamageByEntityEvent event) {
        if (!blow(event.getCause()) || !(event.getEntity() instanceof LivingEntity victim) || !active()) return;
        LivingEntity source = source(event);
        if (source == null || source == victim) return;
        if (reality.charmed(source, victim) || reality.misses(source, victim)) {
            event.setCancelled(true);
            return;
        }
        double might = status.might(source);
        if (might < 1) event.setDamage(event.getDamage() * might);
    }

    /** 빛나는 적에게 쏠 때, 뒤에서 벨 때, 균열이 난 적을 때릴 때 늘어나는 피해 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBoost(EntityDamageByEntityEvent event) {
        if (!blow(event.getCause()) || !(event.getEntity() instanceof LivingEntity target) || !active()) return;
        Player player = attacker(event);
        Wound wound = player == null ? null : wounds.get(target.getUniqueId());
        if (wound != null && wound.until() > System.currentTimeMillis()) event.setDamage(event.getDamage() * (1 + wound.percent() / 100));
        Rune rune = player == null ? null : rune(event);
        if (rune != null && force.harmable(player, target)) event.setDamage(event.getDamage() * rare.boost(player, rune, target) * might.boost(player, rune, target) * darkforest.runes().multiplier(player, target, rune));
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
        if (!blow(event.getCause()) || landed(event) <= 0 || !(event.getEntity() instanceof LivingEntity target) || !active()) return;
        Player player = attacker(event);
        boolean shot = event.getDamager() instanceof Projectile;
        if (player != null && player != target && (target instanceof Player || target instanceof Enemy)) engage(fighter(player), target.getUniqueId(), System.currentTimeMillis()); // 룬이 없어도 전투 중
        if (player != null && !shot) swing(player);
        if (player == null || !force.harmable(player, target)) return;
        if (!shot && !charged(player)) return;
        Rune rune = rune(event);
        double dealt = Math.min(landed(event), target.getHealth() + target.getAbsorptionAmount());
        double weight = event.getDamager() instanceof Trident trident ? weight(trident.getItem()) : shot ? 1 : weight(player.getInventory().getItemInMainHand());
        // 쏜 사람은 다른 스레드에 있을 수 있음
        if (shot) Scheduler.runEntity(plugin, player, () -> struck(player, rune, target, true, dealt, weight));
        else struck(player, rune, target, false, dealt, weight);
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

    private void struck(Player player, Rune rune, LivingEntity target, boolean shot, double dealt, double weight) {
        Fighter fighter = fighter(player);
        engage(fighter, target.getUniqueId(), System.currentTimeMillis());
        fighter.target = target;
        fighter.ranged = shot;
        if (rune == null) return;
        switch (rune.element().id()) {
            case "void" -> {
                if (epic.primed(player) || counted(fighter, rune, "sever", weight)) epic.sever(player, rune);
            }
            case "flame" -> flame(player, rune, target);
            case "frost" -> frost(player, rune, target);
            case "thunder" -> thunder(player, fighter, rune, target, dealt, weight);
            case "poison" -> poison(player, rune, target);
            case "wind" -> wind(player, fighter, rune, target, dealt);
            case "earth" -> earth(player, fighter, rune, target, weight);
            case "blood" -> blood.struck(player, rune, target, dealt);
            case "light" -> rare.light(player, rune, target, rune.has("blind") && counted(fighter, rune, "blind", weight), rune.has("pillar-damage") && counted(fighter, rune, "pillar", weight));
            case "dark" -> rare.dark(player, rune, target, rune.has("clones") && counted(fighter, rune, "clone", weight));
            case "gravity" -> rare.gravity(player, rune, target, rune.has("pull-damage") && counted(fighter, rune, "pull", weight));
            case "space" -> { if (counted(fighter, rune, "cut", weight)) might.cut(player, rune); }
            case "destruction" -> might.ruin(player, rune, target, dealt, counted(fighter, rune, "shatter", weight));
            case "time" -> reality.time(player, rune, target, dealt, rune.has("stop-time") && counted(fighter, rune, "stop", weight));
            case "chaos" -> reality.chaos(player, rune, target, rune.has("charm-time") && counted(fighter, rune, "charm", weight));
            case "fate" -> reality.fate(player, rune, target, dealt, rune.has("dice-damage") && counted(fighter, rune, "dice", weight));
            default -> { } // 갑옷 룬은 맞을 때, 전쟁과 포식은 전투 중에 저절로 동작
        }
        darkforest.runes().hit(player, target, dealt, rune);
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
        if (runes.kind("bow", hand)) return; // 활은 화살에 궤적이 남음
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

    /** 화살이 지나간 자리에 속성의 빛줄기를 남김 */
    private void trail(Projectile shot, Rune rune) {
        ConfigurationSection s = runes.config().getConfigurationSection("combat.trail");
        if (s == null || !s.getBoolean("enabled", true)) return;
        fx.sound(shot.getLocation(), rune, "slash");
        trail(shot, rune, shot.getLocation(), (float) Math.clamp(s.getDouble("width", 0.6), 0.1, 4), Math.clamp(s.getInt("max-ticks", 60), 1, 200));
    }

    private void trail(Projectile shot, Rune rune, Location from, float width, int left) {
        trails.put(shot.getUniqueId(), from);
        Scheduler.runEntityLater(plugin, shot, () -> {
            if (!trails.containsKey(shot.getUniqueId())) return; // 이미 맞음
            Location at = shot.getLocation();
            boolean moved = at.getWorld() == from.getWorld() && at.distanceSquared(from) > 0.01; // 쏜 직후에는 아직 움직이지 않았을 수 있음
            if (moved) streak(rune, from, at, width);
            if (left <= 0 || at.getWorld() != from.getWorld()) trails.remove(shot.getUniqueId());
            else trail(shot, rune, moved ? at : from, width, left - 1);
        }, 1);
    }

    /** 이 속성의 그림이 있는지. 애드온이 더한 속성에는 없을 수 있고, 그때는 파티클만 보임 */
    private boolean drawn(String kind, Rune rune) { return darkforest.textures().itemNames().contains("fx_" + kind + "_" + rune.element().id() + "_0"); }

    private void streak(Rune rune, Location from, Location to, float width) {
        if (drawn("trail", rune)) fx.beam("trail_" + rune.element().id(), from, to, width);
        fx.particles(to, runes.config().getString("elements." + rune.element().id() + ".particle", ""), 2, 0.08);
    }

    /** 맞은 자리까지 이어 그림 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLand(ProjectileHitEvent event) {
        Location from = trails.remove(event.getEntity().getUniqueId());
        Rune rune = from == null ? null : runes.book().rune(event.getEntity().getPersistentDataContainer().get(arrowKey, PersistentDataType.STRING));
        if (rune == null) return;
        Location to = event.getHitEntity() instanceof LivingEntity target ? RuneFx.middle(target) : event.getEntity().getLocation();
        if (to.getWorld() == from.getWorld() && to.distanceSquared(from) > 0.04 && to.distanceSquared(from) < 256) streak(rune, from, to, (float) Math.clamp(runes.config().getDouble("combat.trail.width", 0.6), 0.1, 4));
    }

    /** 휘두를 때마다 속성에 맞는 검격과 소리를 냄. 보여 주기만 하며 피해는 없음 */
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
        if (drawn("slash", rune)) fx.slash("slash_" + rune.element().id(), eye.clone().add(way.clone().multiply(1.1)).add(0, roll > 90 ? 0.4 : -0.4, 0), scale, roll);
        String particle = runes.config().getString("elements." + rune.element().id() + ".particle", "");
        for (int i = -3; i <= 3; i++) fx.particles(eye.clone().add(way.clone().rotateAroundY(i * 0.27).multiply(scale * 0.5)).add(0, -0.4 + i * (roll > 90 ? 0.1 : -0.1), 0), particle, 1, 0.05);
        fx.sound(eye, rune, "slash");
    }

    // ------------------------------------------------------------ 화염
    private void flame(Player player, Rune rune, LivingEntity target) {
        burn(player, rune, target);
        if (rune.has("spread-targets")) on(target, () -> { // 가까운 적에게 옮겨붙음
            int left = rune.whole("spread-targets");
            for (LivingEntity enemy : force.enemies(player, target.getLocation(), rune.number("spread-radius"))) if (enemy != target && left-- > 0) burn(player, rune, enemy);
        });
    }

    private void burn(Player player, Rune rune, LivingEntity target) {
        on(target, () -> {
            badges.put(target, "burn", rune.millis("duration"), 0);
            fx.burst("flame", RuneFx.middle(target), 1.3f);
            fx.particles(RuneFx.middle(target), "flame", 6, 0.3);
            status.loop(target, "flame", 20, rune.ticks("duration"), enemy -> {
                force.damage(player, enemy, rune.number("damage"), true);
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
            badges.put(target, "chill", rune.millis("duration"), 0);
            fx.burst("frost", RuneFx.middle(target), 1.2f);
            fx.particles(RuneFx.middle(target), "snowflake", 8, 0.35);
            if (!rune.has("stacks")) return;
            long now = System.currentTimeMillis();
            Frost before = frosts.get(target.getUniqueId());
            if (before != null && before.immune() > now) return;
            int stacks = (before == null || before.until() < now ? 0 : before.stacks()) + 1;
            if (stacks < rune.whole("stacks")) {
                frosts.put(target.getUniqueId(), new Frost(stacks, now + rune.millis("stack-keep"), 0));
                badges.put(target, "chill", rune.millis("stack-keep"), stacks);
                target.setFreezeTicks(Math.max(target.getFreezeTicks(), (int) (target.getMaxFreezeTicks() * 0.9 * stacks / Math.max(1, rune.whole("stacks"))))); // 화면 가장자리가 점점 얼어붙음
                return;
            }
            int freeze = rune.ticks("freeze");
            frosts.put(target.getUniqueId(), new Frost(0, 0, now + rune.millis("freeze") + rune.millis("immune")));
            badges.remove(target.getUniqueId(), "chill");
            badges.put(target, "freeze", rune.millis("freeze"), 0);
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
    private void thunder(Player player, Fighter fighter, Rune rune, LivingEntity target, double dealt, double weight) {
        force.damage(player, target, dealt * rune.number("damage-percent") / 100, true);
        boolean storm = rune.has("strikes") && counted(fighter, rune, "strike", weight), stun = rune.has("stun") && counted(fighter, rune, "stun", weight);
        on(target, () -> {
            fx.particles(RuneFx.middle(target), "electric_spark", 16, 0.4);
            fx.burst("thunder", RuneFx.middle(target), 1.5f);
            fx.sound(target.getLocation(), rune, "hit");
            if (stun) status.hold(target, rune.ticks("stun"));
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
            badges.remove(target.getUniqueId(), "venom");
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
        badges.put(target, "venom", rune.millis("duration"), venom.stacks);
        if (rune.has("heal-cut")) status.cutHealing(target, rune.number("heal-cut"), rune.ticks("duration"));
        return venom;
    }

    // ------------------------------------------------------------ 바람
    private void wind(Player player, Fighter fighter, Rune rune, LivingEntity target, double dealt) {
        int ticks = rune.ticks("duration");
        status.change(player, Attribute.ATTACK_SPEED, "wind_attack", Operation.ADD_SCALAR, rune.number("attack-speed") / 100, ticks);
        if (rune.has("speed")) status.change(player, Attribute.MOVEMENT_SPEED, "wind_speed", Operation.ADD_SCALAR, rune.number("speed") / 100, ticks);
        badges.put(player, "wind", rune.millis("duration"), 0);
        fx.particles(player.getLocation().add(0, 0.3, 0), "cloud", 3, 0.2);
        if (!rune.has("rush-speed")) return;
        long now = System.currentTimeMillis();
        fighter.blows.addLast(new Blow(target.getUniqueId(), now, dealt));
        while (!fighter.blows.isEmpty() && fighter.blows.getFirst().at() < now - rune.millis("rush-window")) fighter.blows.removeFirst();
        double total = fighter.blows.stream().filter(blow -> blow.target().equals(target.getUniqueId())).mapToDouble(Blow::damage).sum();
        AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || total < max.getValue() * rune.number("rush-percent") / 100 || !take(player, "wind-rush", rune.millis("rush-every"))) return;
        fighter.blows.clear();
        badges.put(player, "rush", rune.millis("rush-duration"), 0);
        status.change(player, Attribute.MOVEMENT_SPEED, "wind_rush", Operation.ADD_SCALAR, rune.number("rush-speed") / 100, rune.ticks("rush-duration"));
        if (rune.has("rush-attack")) status.change(player, Attribute.ATTACK_SPEED, "wind_rush_attack", Operation.ADD_SCALAR, rune.number("rush-attack") / 100, rune.ticks("rush-duration"));
        if (rune.has("gale-damage")) epic.gale(player, rune);
        fx.ground("gust", player.getLocation(), 3.4f);
        fx.ring(player.getLocation(), 1.2, "cloud");
        fx.sound(player.getLocation(), rune, "rush");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        Fighter fighter = fighter(player);
        int sneak = ++fighter.sneaks; // 뗐다가 다시 누르면 처음부터
        if (event.isSneaking() && active()) REALMS.forEach((element, skill) -> {
            Worn realm = worn(player, element);
            if (realm != null && RuneLaw.full(realm, skill.getFirst())) Scheduler.runPlayerLater(plugin, player, () -> {
                Worn now = worn(player, element);
                if (fighter.sneaks != sneak || !player.isSneaking() || player.isDead() || status.held(player) || !active() || now == null || !RuneLaw.full(now, skill.getFirst())) return;
                switch (element) {
                    case "creation" -> epic.realm(player, now);
                    case "order" -> law.court(player, now);
                    default -> law.tree(player, now);
                }
            }, Math.max(1, realm.top().ticks(skill.getLast())));
        });
        if (event.isSneaking() && active()) darkforest.runes().focus(player, id -> fighter.sneaks == sneak && player.isSneaking() && !player.isDead() && !status.held(player) && active() ? worn(player, id) : null);
        Rune rune = event.isSneaking() && active() ? held(player) : null;
        if (rune == null) return;
        // 계속 웅크린 채 같은 룬을 들고 있는 동안만 그 룬을 돌려줌
        Supplier<Rune> focused = () -> {
            Rune now = held(player);
            return fighter.sneaks == sneak && player.isSneaking() && !player.isDead() && !player.isInsideVehicle() && !status.held(player) && active() && now != null && now.id().equals(rune.id()) ? now : null;
        };
        List<String> skill = FOCUS.get(rune.element().id());
        if (skill == null || !rune.has(skill.getFirst())) return;
        Scheduler.runPlayerLater(plugin, player, () -> {
            Rune now = focused.get();
            if (now == null) return;
            switch (now.element().id()) {
                case "void" -> blink(player, now);
                case "blood" -> blood.focus(player, now, focused);
                case "light" -> rare.ray(player, now);
                case "dark" -> rare.step(player, now);
                case "space" -> might.gate(player, now);
                case "destruction" -> might.doom(player, now);
                case "war" -> might.charge(player, now);
                case "devour" -> might.maw(player, now);
                case "time" -> reality.rewind(player, now);
                case "chaos" -> reality.swap(player, now);
                case "fate" -> reality.scale(player, now);
                default -> rare.slam(player, now);
            }
        }, Math.max(1, rune.ticks(skill.getLast())));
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
        if (to == null || !player.getWorld().getWorldBorder().isInside(to) || !take(player, "void-blink", rune.millis("blink-every"))) return;
        Location from = player.getLocation(), goal = to;
        for (double at = 0; at < from.distance(goal); at += 0.6) fx.particles(from.clone().add(way.clone().multiply(at)).add(0, 1, 0), "reverse_portal", 3, 0.12);
        fx.burst("void", from.clone().add(0, 1, 0), 2.6f);
        fx.sound(from, rune, "blink");
        epic.leapt(player, rune, from);
        player.setFallDistance(0);
        Scheduler.teleport(plugin, player, goal);
        Scheduler.runPlayerLater(plugin, player, () -> {
            fx.burst("void", player.getLocation().add(0, 1, 0), 2.6f);
            fx.particles(player.getLocation().add(0, 1, 0), "reverse_portal", 20, 0.4);
        }, 2);
    }

    /** 몸이 들어갈 자리인지. 네 모서리와 발, 허리, 머리를 확인 */
    static boolean roomy(Location at) {
        for (double x : new double[] {-0.3, 0.3}) for (double z : new double[] {-0.3, 0.3}) for (double y : new double[] {0.05, 0.9, 1.75}) {
            Block block = at.clone().add(x, y, z).getBlock();
            if (!block.isPassable() || block.getType() == Material.LAVA) return false;
        }
        return true;
    }

    // ------------------------------------------------------------ 대지
    private void earth(Player player, Fighter fighter, Rune rune, LivingEntity target, double weight) {
        boolean spike = rune.has("spike-damage") && counted(fighter, rune, "spike", weight);
        long now = System.currentTimeMillis();
        wounds.merge(target.getUniqueId(), new Wound(rune.number("wound"), now + rune.millis("duration")), (before, fresh) -> before.until() > now && before.percent() > fresh.percent() ? before : fresh);
        on(target, () -> {
            badges.put(target, "crack", rune.millis("duration"), 0);
            fx.dust(RuneFx.middle(target), AMBER, 1.1f, 6, 0.3);
            if (!spike) return;
            Location ground = target.getLocation();
            fx.rise("earth", ground, 2.4f, 2.4f);
            fx.ground("quake", ground, 2.6f);
            fx.debris(ground, Material.STONE, 25, 0.5);
            fx.sound(ground, rune, "spike");
            force.damage(player, target, rune.number("spike-damage"), true, enemy -> force.push(enemy, enemy.getLocation(), 0, rune.number("spike-lift")));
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
        for (LivingEntity enemy : force.enemies(player, at, radius)) force.damage(player, enemy, rune.number("quake-damage"), true, hit -> {
            status.root(hit, rune.ticks("quake-root"));
            badges.put(hit, "root", rune.millis("quake-root"), 0);
        });
    }

    // ------------------------------------------------------------ 물
    /** 적에게 맞았을 때. 수치는 새긴 부위만큼 더해짐 */
    private void water(Player player, Fighter fighter, Worn worn) {
        Rune rune = worn.top();
        double heal = worn.sum("heal");
        badges.put(player, "regen", rune.millis("duration"), 0);
        status.loop(player, "water", 20, rune.ticks("duration"), self -> {
            force.heal(self, heal);
            fx.ground("splash", self.getLocation(), 1.6f);
            fx.particles(self.getLocation().add(0, 1, 0), "splash", 6, 0.35);
        });
        if (!rune.has("shield") || !counted(fighter, rune, "wash", 1)) return;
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
                    badges.put(hit, "soaked", rune.millis("wave-slow-time"), 0);
                    status.change(hit, Attribute.MOVEMENT_SPEED, "water_slow", Operation.MULTIPLY_SCALAR_1, -Math.min(100, slow) / 100, rune.ticks("wave-slow-time"));
                    Scheduler.runEntity(plugin, player, () -> force.heal(player, heal));
                });
            }, 1L + i * 3L);
        }
    }

    // ------------------------------------------------------------ 강철
    /** 다른 계산이 모두 끝난 뒤 죽을 피해인지 봄 */
    private void survive(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || absolute(event.getCause()) || !active()) return;
        Worn order = worn(player, "order");
        if (order != null) law.cap(player, order, event);
        if (event.getFinalDamage() < player.getHealth()) return;
        Rune fate = held(player);
        if (fate != null && fate.is("fate")) reality.refuse(player, fate, event);
        Worn soul = event.isCancelled() ? null : worn(player, "soul");
        if (soul != null) rare.revive(player, soul, event);
    }

    /** 고정 피해는 방어구, 보호 인챈트, 저항을 무시함 */
    @SuppressWarnings("deprecation") // 줄어든 몫을 하나씩 지우는 다른 방법이 없음
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFinal(EntityDamageEvent event) {
        if (force.pure() && event instanceof EntityDamageByEntityEvent) for (var part : List.of(EntityDamageEvent.DamageModifier.ARMOR, EntityDamageEvent.DamageModifier.RESISTANCE, EntityDamageEvent.DamageModifier.MAGIC)) if (event.isApplicable(part)) event.setDamage(part, 0);
        survive(event);
    }

    private static boolean absolute(DamageCause cause) { return cause == DamageCause.VOID || cause == DamageCause.KILL || cause == DamageCause.SUICIDE; }

    /** 강철은 갑옷에 새기는 룬이라 수치는 새긴 부위만큼 더해짐 */
    private Worn steel(EntityDamageEvent event) {
        return event.getEntity() instanceof Player player && !absolute(event.getCause()) && active() ? worn(player, "steel") : null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGuard(EntityDamageEvent event) {
        if (force.pure() || absolute(event.getCause()) || !(event.getEntity() instanceof Player player)) return;
        for (double less : new double[] {blood.reduce(player), epic.reduce(player), might.reduce(player, active() ? held(player) : null)}) if (less > 0) event.setDamage(event.getDamage() * (1 - Math.min(80, less) / 100)); // 정신집중하는 동안과 창세의 영역 안
        Worn soul = active() ? worn(player, "soul") : null;
        if (soul != null) event.setDamage(event.getDamage() * (1 - Math.min(80, rare.reduce(player, soul)) / 100));
        if (active()) event.setDamage(event.getDamage() * darkforest.runes().received(player, id -> worn(player, id)));
        Worn order = active() && event instanceof EntityDamageByEntityEvent ? worn(player, "order") : null;
        LivingEntity source = order == null ? null : source((EntityDamageByEntityEvent) event);
        if (source != null) event.setDamage(event.getDamage() * (1 - Math.min(80, law.reduce(player, order, source)) / 100));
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
        if (!(event.getEntity() instanceof Player player) || landed(event) <= 0) return;
        long now = System.currentTimeMillis();
        Fighter fighter = fighter(player);
        if (event instanceof EntityDamageByEntityEvent by) {
            Entity source = by.getDamager() instanceof Projectile shot && shot.getShooter() instanceof LivingEntity shooter ? shooter : by.getDamager();
            engage(fighter, source.getUniqueId(), now);
            if (blow(event.getCause()) && source instanceof LivingEntity attacker && attacker != player && active()) {
                struckBy(player, fighter, attacker);
                darkforest.runes().hurt(player, attacker, landed(event), id -> worn(player, id));
            }
        }
        Worn soul = active() ? worn(player, "soul") : null;
        if (soul != null) rare.despair(player, soul, player.getHealth() - event.getFinalDamage());
        Worn creation = active() ? worn(player, "creation") : null;
        if (creation != null) epic.remake(player, creation, player.getHealth() - event.getFinalDamage());
        Worn rune = steel(event);
        if (rune != null) tempered(player, fighter, rune, now, landed(event));
    }

    /** 적의 공격에 맞으면 나가는 갑옷 룬. 룬이 준 피해로는 나가지 않음 */
    private void struckBy(Player player, Fighter fighter, LivingEntity attacker) {
        Worn water = worn(player, "water"), soul = worn(player, "soul"), creation = worn(player, "creation"), order = worn(player, "order"), life = worn(player, "life");
        if (order != null) law.struck(player, order, attacker, order.has("judge-damage") && counted(fighter, order.top(), "judge", 1));
        if (life != null && life.has("erase") && counted(fighter, life.top(), "erase", 1)) law.erase(player, life, attacker);
        if (water != null) water(player, fighter, water);
        if (soul != null) rare.soul(player, soul, attacker);
        if (creation != null && force.harmable(player, attacker)) epic.struck(player, creation, attacker);
    }

    /** 맞을 때마다 단단해짐 */
    private void tempered(Player player, Fighter fighter, Worn worn, long now, double taken) {
        Rune rune = worn.top();
        fighter.reducedUntil = now + rune.millis("duration");
        badges.put(player, "guard", rune.millis("duration"), 0);
        if (fighter.stanceUntil > now) {
            fighter.soaked += taken;
            return;
        }
        if (!rune.has("stance-hits") || cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault("steel", 0L) > now || !counted(fighter, rune, "stance", 1)) return;
        take(player, "steel", rune.millis("stance-time") + rune.millis("stance-every"));
        int ticks = rune.ticks("stance-time");
        fighter.stanceUntil = now + rune.millis("stance-time");
        fighter.soaked = 0;
        badges.put(player, "stance", rune.millis("stance-time"), 0);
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
        String every = TIMED.get(element);
        if (every == null || !rune.has(every)) return;
        long now = System.currentTimeMillis();
        Long due = fighter.due.putIfAbsent(element, now + rune.millis(every)); // 전투를 시작하고 그만큼 지나야 처음 나감
        if (due == null || due > now || !near(player, fighter, rune)) return;
        fighter.due.put(element, now + rune.millis(every));
        switch (element) {
            case "flame" -> flameStrike(player, fighter, rune);
            case "earth" -> quake(player, rune);
            case "gravity" -> rare.field(player, rune, fighter.target);
            case "space" -> might.distort(player, rune, fighter.target);
            case "destruction" -> might.wreck(player, rune, fighter.target);
            case "war" -> might.cry(player, rune);
            case "devour" -> might.feed(player, rune);
            case "time" -> reality.zone(player, rune, fighter.target);
            case "chaos" -> reality.world(player, rune, fighter.target);
            default -> {
                Worn water = worn(player, "water");
                if (water != null) wave(player, water);
            }
        }
    }

    /** 허공에 쓰지 않도록 맞을 만한 적이 있을 때까지 기다림 */
    private boolean near(Player player, Fighter fighter, Rune rune) {
        double reach = switch (rune.element().id()) { // 마지막으로 때린 적의 자리에 나가는 기술
            case "gravity", "space", "destruction" -> 16;
            case "time", "chaos" -> 48;
            default -> 0;
        };
        if (reach > 0) return fighter.target != null && fighter.target.isValid() && fighter.target.getWorld() == player.getWorld() && fighter.target.getLocation().distanceSquared(player.getLocation()) < reach * reach && force.harmable(player, fighter.target);
        double range = switch (rune.element().id()) {
            case "flame" -> rune.number("strike-range");
            case "earth" -> rune.number("quake-radius");
            case "war" -> rune.number("cry-radius");
            case "devour" -> rune.number("feed-radius");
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
        wounds.values().removeIf(wound -> wound.until() < now);
        frosts.values().removeIf(frost -> frost.until() < now && frost.immune() < now);
        trails.keySet().removeIf(id -> plugin.getServer().getEntity(id) == null);
        status.prune();
        blood.prune();
        rare.prune();
        epic.prune();
        might.prune();
        reality.prune();
        law.prune();
        if (!active()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Fighter fighter = fighters.get(player.getUniqueId());
            if (fighter == null || fighter.until < now) continue;
            Scheduler.runEntity(plugin, player, () -> {
                if (player.isDead() || status.held(player)) return;
                Rune rune = held(player);
                Worn water = worn(player, "water");
                if (rune != null && rune.is("war")) might.rouse(player, rune);
                if (rune != null && rune.is("time")) reality.remember(player, rune);
                if (rune != null && !rune.is("water")) timed(player, fighter, rune.element().id(), rune);
                if (water != null) timed(player, fighter, "water", water.top());
                Worn creation = worn(player, "creation");
                if (creation != null) epic.sustain(player, creation);
                Worn life = worn(player, "life");
                if (life != null) law.sustain(player, life);
                darkforest.runes().tick(player, id -> worn(player, id));
            });
        }
    }

    // ------------------------------------------------------------ 화살과 삼지창
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getProjectile() instanceof Projectile shot)) return;
        if (!drawn(event)) return; // 살짝 당긴 화살에는 룬이 실리지 않음
        tag(shot, event.getBow());
        Rune rune = shown(runes.engravedRune(event.getBow()));
        if (rune != null && runes.fits(rune, event.getBow()) && active()) trail(shot, rune);
    }

    /** 활을 끝까지 당겼는지. 쇠뇌는 언제나 true */
    private boolean drawn(EntityShootBowEvent event) {
        return event.getBow() == null || event.getBow().getType() != Material.BOW || event.getForce() * 100 >= runes.config().getDouble("combat.min-draw", 90) - 1e-3;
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
        badges.clear(event.getPlayer().getUniqueId());
        blood.quit(event.getPlayer());
        rare.quit(event.getPlayer());
        epic.quit(event.getPlayer());
        might.quit(event.getPlayer());
        reality.died(event.getPlayer());
        law.died(event.getPlayer());
    }

    public void shutdown() {
        epic.shutdown();
        badges.shutdown();
        blood.shutdown();
        status.shutdown();
    }
}
