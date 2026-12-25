package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyHook;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.darkforest.pylon.Pylon;
import io.github.lumpq.darkforest.pylon.PylonFeature;
import io.github.lumpq.darkforest.pylon.PylonRecord;
import io.github.lumpq.darkforest.pylon.event.PylonEvent;
import io.github.lumpq.darkforest.pylon.event.PylonIntrusionEvent;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.block.Beacon;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** 파일런의 설치, 활성화, 보호 구역, 파괴와 그에 따른 가문 합병 */
public final class PylonService implements FamilyHook {
    public static final String ITEM = "pylon";

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;
    private final Notice notice;
    private final JsonFile<PylonState> file;
    private final PylonState state;
    private final List<PylonData> pylons;
    private final PylonStorage storage;
    private final GiftBox gifts;
    private final RedeemService redeem;
    private final PylonRecipe recipe;
    /** 보호 구역에 들어와 있는 적: 플레이어 → 가문 이름(소문자) */
    private final Map<UUID, Set<String>> inside = new ConcurrentHashMap<>();
    /** 같은 침입을 반복해서 알리지 않도록 함: 플레이어:가문 → 다음에 알릴 수 있는 시각 */
    private final Map<String, Long> alerted = new ConcurrentHashMap<>();

    public PylonService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
        this.notice = new Notice(plugin, "pylon.messages");
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("pylon/state.json"), PylonState.class, PylonState::new, plugin.getLogger());
        this.state = file.load().normalized();
        this.pylons = new CopyOnWriteArrayList<>(state.pylons);
        this.storage = new PylonStorage(darkforest);
        this.gifts = new GiftBox(darkforest, this);
        this.redeem = new RedeemService(darkforest, this);
        this.recipe = new PylonRecipe(darkforest, this);
        families.hook(this);
    }

    FileConfiguration config() { return plugin.getConfig(); }
    public Notice notice() { return notice; }
    public PylonStorage storage() { return storage; }
    public GiftBox gifts() { return gifts; }
    public RedeemService redeem() { return redeem; }
    PylonRecipe recipe() { return recipe; }
    PylonState state() { return state; }
    static String key(String family) { return family.toLowerCase(Locale.ROOT); }

    void save() {
        synchronized (state) {
            state.pylons = new ArrayList<>(pylons);
            file.save(state);
        }
    }

    /** 파일런 규칙이 적용되는지. 아니면 신호기는 바닐라 그대로 동작 */
    public boolean enabled() {
        return config().getBoolean("pylon.enabled", true) && families.enabled()
                && (!config().getBoolean("pylon.only-during-game", true) || darkforest.game().isRunning());
    }

    /** 메뉴의 기능을 켰는지 (pylon.features) */
    public boolean feature(PylonFeature feature) { return config().getBoolean("pylon.features." + feature.id(), true); }

    /** 설정을 다시 읽은 뒤 호출. 창고의 크기와 제목, 조합법을 다시 적용 */
    public void reload() {
        storage.reload();
        recipe.apply();
    }

    // ------------------------------------------------------------ 잃은 파일런
    public int lost(String family) {
        synchronized (state) {
            return state.lost.getOrDefault(key(family), 0);
        }
    }

    void addLoss(String family) {
        synchronized (state) {
            state.lost.merge(key(family), 1, Integer::sum);
        }
        save();
    }

    boolean takeLoss(String family) {
        synchronized (state) {
            int count = lost(family);
            if (count <= 0) return false;
            if (count == 1) state.lost.remove(key(family));
            else state.lost.put(key(family), count - 1);
        }
        save();
        return true;
    }

    /** 파일런을 지급. 그사이 나갔으면 리더가 다음에 접속할 때 지급 */
    void supply(Player player, int amount) {
        FamilyData family = families.familyOf(player.getUniqueId());
        Scheduler.runEntity(plugin, player, () -> give(player, amount), () -> {
            if (family == null) return;
            synchronized (state) {
                state.owed.merge(key(family.familyName()), amount, Integer::sum);
            }
            save();
        });
    }

    void joined(Player player) {
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null || !families.isLeader(player.getUniqueId())) return;
        Integer amount;
        synchronized (state) {
            amount = state.owed.remove(key(family.familyName()));
        }
        if (amount == null) return;
        save();
        supply(player, amount);
    }

    // ------------------------------------------------------------ 기록과 알림 선택
    /** 가문의 기록에 한 줄 추가. pylon.log.types 에 없는 종류는 남기지 않음 */
    void record(String family, String type, String player, String other, String location) {
        if (!feature(PylonFeature.LOG) || !config().getStringList("pylon.log.types").contains(type)) return;
        int size = Math.clamp(config().getInt("pylon.log.size", 100), 1, 1000);
        PylonState.Entry entry = new PylonState.Entry();
        entry.time = System.currentTimeMillis();
        entry.type = type;
        entry.player = player;
        entry.family = other;
        entry.location = location;
        synchronized (state) {
            List<PylonState.Entry> entries = state.logs.computeIfAbsent(key(family), key -> new ArrayList<>());
            entries.add(entry);
            if (entries.size() > size) entries.subList(0, entries.size() - size).clear();
        }
        save();
    }

    /** 최근 순서 */
    public List<PylonRecord> log(String family) {
        synchronized (state) {
            return state.logs.getOrDefault(key(family), List.of()).reversed().stream()
                    .map(entry -> new PylonRecord(Instant.ofEpochMilli(entry.time), entry.type, entry.player, entry.family, entry.location)).toList();
        }
    }

    /** @param alert "메시지 키:game" 또는 "메시지 키:discord" */
    boolean muted(String family, String alert) {
        synchronized (state) {
            return feature(PylonFeature.ALERTS) && state.muted.getOrDefault(key(family), Set.of()).contains(alert);
        }
    }

    void mute(String family, List<String> alerts, boolean mute) {
        synchronized (state) {
            Set<String> muted = state.muted.computeIfAbsent(key(family), key -> new HashSet<>());
            if (mute) muted.addAll(alerts);
            else alerts.forEach(muted::remove);
        }
        save();
    }

    /** 가문이 끄지 않은 알림만 게임과 Discord로 보냄 */
    void alert(FamilyData family, String key, Var... vars) {
        if (!muted(family.familyName(), key + ":game")) notice.send(families.online(family), key, vars);
        if (!muted(family.familyName(), key + ":discord")) families.notifyDiscord(family, notice.discord(key, vars));
    }

    // ------------------------------------------------------------ 조회
    public List<PylonData> all() { return List.copyOf(pylons); }

    public List<PylonData> of(String family) {
        return pylons.stream().filter(pylon -> pylon.family.equalsIgnoreCase(family)).toList();
    }

    public PylonData at(Block block) {
        for (PylonData pylon : pylons) if (pylon.at(block)) return pylon;
        return null;
    }

    public PylonData byId(String id) {
        return pylons.stream().filter(pylon -> pylon.id.equals(id)).findFirst().orElse(null);
    }

    boolean inBarrier(Block block) {
        return block.getType() == Material.BARRIER && pylons.stream().anyMatch(pylon -> pylon.above(block));
    }

    private double half() { return Math.max(1, config().getDouble("pylon.zone.size", 100)) / 2; }

    /** 활성화된 보호 구역의 가문 이름(소문자) */
    public Set<String> zonesAt(Location location) {
        Set<String> zones = new HashSet<>();
        double half = half();
        for (PylonData pylon : pylons) if (pylon.active && pylon.covers(location, half)) zones.add(key(pylon.family));
        return zones;
    }

    public static Pylon view(PylonData pylon) {
        return new Pylon(UUID.fromString(pylon.id), pylon.family, pylon.location(), pylon.active);
    }

    // ------------------------------------------------------------ 아이템
    public ItemStack item(int amount) {
        ItemStack item = darkforest.items().create(ITEM, amount);
        return item != null ? item : SnowItem.of(Material.BEACON).amount(amount).name("<#7fe0c8>파일런").build();
    }

    public void give(Player player, int amount) { SnowItem.of(item(amount)).giveOrDrop(player); }

    // ------------------------------------------------------------ 설치
    /** @return 설치할 수 없는 이유(메시지 키). 설치할 수 있으면 null */
    String refusal(Player player, Block block) {
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null) return "no-family";
        if (config().getBoolean("pylon.place.leader-only", false) && !families.isLeader(player.getUniqueId())) return "place-leader-only";
        List<String> worlds = config().getStringList("pylon.place.worlds");
        if (worlds.isEmpty() ? block.getWorld().getEnvironment() != World.Environment.NORMAL : !worlds.contains(block.getWorld().getName())) return "place-world";
        if (!heightAllowed(block)) return "place-height";
        List<PylonData> own = of(family.familyName());
        int limit = config().getInt("pylon.place.max-per-family", 0);
        if (limit > 0 && own.size() >= limit) return "place-limit";
        Location location = block.getLocation().add(0.5, 0, 0.5);
        double half = half();
        if (!own.isEmpty() && config().getBoolean("pylon.place.inside-own-zone", true)) {
            boolean needActive = config().getBoolean("pylon.place.require-active-zone", true);
            if (own.stream().noneMatch(pylon -> (pylon.active || !needActive) && pylon.covers(location, half))) return "place-outside";
        }
        if (config().getBoolean("pylon.place.deny-in-enemy-zone", true)
                && pylons.stream().anyMatch(pylon -> !pylon.family.equalsIgnoreCase(family.familyName()) && pylon.covers(location, half))) return "place-enemy";
        if (config().getBoolean("pylon.barrier", true)) {
            for (int y = block.getY() + 1; y < block.getWorld().getMaxHeight(); y++) {
                if (!block.getWorld().getBlockAt(block.getX(), y, block.getZ()).getType().isAir()) return "place-blocked";
            }
        }
        return null;
    }

    /** 설치할 수 있는 높이. pylon.place.height 가 sea-level 이면 월드의 해수면 */
    int height(World world) {
        String value = config().getString("pylon.place.height", "sea-level");
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return world.getSeaLevel();
        }
    }

    /** 메시지에 쓰는 이름: 이하, 이상, 정확히 */
    String heightRule() {
        return switch (config().getString("pylon.place.height-rule", "at-or-below").toLowerCase(Locale.ROOT)) {
            case "exact" -> "높이";
            case "at-or-above" -> "이상";
            default -> "이하";
        };
    }

    private boolean heightAllowed(Block block) {
        int limit = height(block.getWorld());
        return switch (heightRule()) {
            case "높이" -> block.getY() == limit;
            case "이상" -> block.getY() >= limit;
            default -> block.getY() <= limit;
        };
    }

    void placed(Player player, Block block) {
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null) return;
        PylonData pylon = new PylonData();
        pylon.family = family.familyName();
        pylon.world = block.getWorld().getName();
        pylon.x = block.getX();
        pylon.y = block.getY();
        pylon.z = block.getZ();
        pylon.placedBy = player.getUniqueId().toString();
        pylon.placedAt = OffsetDateTime.now().toString();
        pylons.add(pylon);
        save();
        if (config().getBoolean("pylon.barrier", true)) barrier(pylon, true);
        announce(pylon, "placed", Var.text("player", nameOf(player)));
        record(pylon.family, "placed", nameOf(player), "", pylon.coordinates());
        event(pylon, PylonEvent.Type.PLACED, player);
    }

    private void barrier(PylonData pylon, boolean place) {
        Location location = pylon.location();
        if (location == null) return;
        Scheduler.runAt(plugin, location, () -> {
            World world = location.getWorld();
            for (int y = pylon.y + 1; y < world.getMaxHeight(); y++) {
                Block block = world.getBlockAt(pylon.x, y, pylon.z);
                if (place ? block.getType().isAir() : block.getType() == Material.BARRIER) block.setType(place ? Material.BARRIER : Material.AIR, false);
            }
        });
    }

    // ------------------------------------------------------------ 파괴
    /** @return 부술 수 없는 이유(메시지 키). 부술 수 있으면 null */
    String breakRefusal(Player player, PylonData pylon) {
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null) return "no-family";
        if (config().getBoolean("pylon.break.leader-only", true) && !families.isLeader(player.getUniqueId())) return "break-leader-only";
        if (family.familyName().equalsIgnoreCase(pylon.family) && !config().getBoolean("pylon.break.allow-own", true)) return "break-own";
        return null;
    }

    /** 블록은 이미 부서졌거나 곧 부서짐. breaker가 null이면 관리자나 외부 원인으로 사라진 것 */
    public void destroy(PylonData pylon, Player breaker) {
        if (!pylons.remove(pylon)) return;
        save();
        barrier(pylon, false);
        Location location = pylon.location();
        storage.drop(pylon, config().getBoolean("pylon.storage.drop-on-destroy", true) ? location : null);
        FamilyData attacker = breaker == null ? null : families.familyOf(breaker.getUniqueId());
        boolean enemy = attacker != null && !attacker.familyName().equalsIgnoreCase(pylon.family);

        String drop = config().getString("pylon.break.drop-pylon", "own").toLowerCase(Locale.ROOT);
        boolean dropped = location != null && breaker != null && breaker.getGameMode() != GameMode.CREATIVE && (drop.equals("always") || (drop.equals("own") && !enemy));
        if (dropped) location.getWorld().dropItemNaturally(location.clone().add(0.5, 0.5, 0.5), item(1));
        if (enemy) addLoss(pylon.family);
        Var[] vars = {Var.text("player", breaker == null ? "-" : nameOf(breaker)), Var.text("attacker", attacker == null ? "-" : attacker.familyName())};
        announce(pylon, breaker == null ? "removed" : "destroyed", vars);
        record(pylon.family, breaker == null ? "removed" : "destroyed", breaker == null ? "" : nameOf(breaker), attacker == null ? "" : attacker.familyName(), pylon.coordinates());
        event(pylon, PylonEvent.Type.DESTROYED, breaker);
        if (!enemy) return;
        announce(attacker, pylon, "destroyed-enemy", vars);
        record(attacker.familyName(), "destroyed-enemy", nameOf(breaker), pylon.family, pylon.coordinates());
        if (config().getBoolean("pylon.break.merge-on-last", true) && of(pylon.family).isEmpty()) {
            FamilyData loser = families.store().byName(pylon.family);
            if (loser == null) return;
            Scheduler.runAsync(plugin, () -> {
                FamilyService.Result result = families.absorb(attacker.familyName(), loser.familyName());
                if (!result.ok()) {
                    plugin.getLogger().warning("파일런 파괴로 인한 합병 실패: " + result.message());
                    return;
                }
                Var[] merge = {Var.text("family", loser.familyName()), Var.text("attacker", attacker.familyName())};
                notice.send(Bukkit.getOnlinePlayers(), "merged", merge);
                FamilyData merged = families.store().byName(attacker.familyName());
                if (merged != null) families.notifyDiscord(merged, notice.discord("merged", merge));
            });
        }
    }

    /** 명령어로 제거. 블록도 함께 지움 */
    public void remove(PylonData pylon) {
        Location location = pylon.location();
        destroy(pylon, null);
        if (location != null) Scheduler.runAt(plugin, location, () -> {
            if (location.getBlock().getType() == Material.BEACON) location.getBlock().setType(Material.AIR);
        });
    }

    /** 새 게임을 시작하기 전에 모두 지움 */
    public void reset() {
        for (PylonData pylon : pylons) {
            Location location = pylon.location();
            pylons.remove(pylon);
            storage.drop(pylon, null);
            barrier(pylon, false);
            if (location != null) Scheduler.runAt(plugin, location, () -> {
                if (location.getBlock().getType() == Material.BEACON) location.getBlock().setType(Material.AIR);
            });
        }
        synchronized (state) {
            state.gifts.clear();
            state.scoutReadyAt.clear();
            state.logs.clear();
            state.lost.clear();
            state.owed.clear();
        }
        inside.clear();
        alerted.clear();
        save();
    }

    // ------------------------------------------------------------ 주기 작업
    /** 전역 작업에서 pylon.check-interval-ticks 마다 호출 */
    public void tick() {
        if (pylons.isEmpty() || !enabled()) return;
        for (PylonData pylon : pylons) {
            Location location = pylon.location();
            if (location != null && location.getWorld().isChunkLoaded(pylon.x >> 4, pylon.z >> 4)) {
                Scheduler.runAt(plugin, location, () -> check(pylon, location));
            }
        }
        int duration = config().getInt("pylon.check-interval-ticks", 20) * 2 + 20;
        List<PotionEffect> own = effects("pylon.zone.family-effects", duration);
        List<PotionEffect> enemy = effects("pylon.zone.enemy-effects", duration);
        for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntity(plugin, player, () -> affect(player, own, enemy));
    }

    private void check(PylonData pylon, Location location) {
        if (!pylons.contains(pylon)) return;
        Block block = location.getBlock();
        if (block.getType() != Material.BEACON) { // 명령어나 다른 플러그인이 지운 경우
            destroy(pylon, null);
            return;
        }
        boolean active = block.getState() instanceof Beacon beacon && beacon.getTier() >= Math.max(1, config().getInt("pylon.required-tier", 1));
        if (active == pylon.active) return;
        pylon.active = active;
        save();
        announce(pylon, active ? "activated" : "deactivated");
        record(pylon.family, active ? "activated" : "deactivated", "", "", pylon.coordinates());
        event(pylon, active ? PylonEvent.Type.ACTIVATED : PylonEvent.Type.DEACTIVATED, null);
    }

    private void affect(Player player, List<PotionEffect> own, List<PotionEffect> enemy) {
        FamilyData family = families.familyOf(player.getUniqueId());
        Set<String> zones = zonesAt(player.getLocation());
        Set<String> before = inside.getOrDefault(player.getUniqueId(), Set.of());
        if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || player.getGameMode() == GameMode.CREATIVE) zones.clear();
        if (family != null && zones.remove(key(family.familyName()))) player.addPotionEffects(own);
        if (family == null && !config().getBoolean("pylon.zone.no-family-is-enemy", false)) zones.clear();
        if (zones.isEmpty()) {
            inside.remove(player.getUniqueId());
            return;
        }
        player.addPotionEffects(enemy);
        for (String owner : zones) if (!before.contains(owner)) intruded(player, family, owner);
        inside.put(player.getUniqueId(), zones);
    }

    private void intruded(Player player, FamilyData family, String owner) {
        FamilyData defender = families.store().byName(owner);
        if (defender == null) return;
        PylonIntrusionEvent event = new PylonIntrusionEvent(player, defender.familyName(), family == null ? null : family.familyName());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        Var[] vars = {Var.text("player", nameOf(player)), Var.text("attacker", family == null ? "-" : family.familyName()), Var.text("family", defender.familyName())};
        notice.send(player, "intruder-self", vars);
        long now = System.currentTimeMillis();
        long[] next = {0};
        alerted.compute(player.getUniqueId() + ":" + owner, (key, until) -> {
            if (until != null && until > now) return until;
            next[0] = 1;
            return now + Math.max(0, config().getLong("pylon.zone.alert-cooldown-seconds", 60)) * 1000;
        });
        if (next[0] == 0) return;
        alert(defender, "intruder", vars);
        record(owner, "intruder", nameOf(player), family == null ? "" : family.familyName(), "");
    }

    void forget(UUID player) { inside.remove(player); }

    /** "haste:3" 형식의 목록. 숫자는 게임에 표시되는 단계 */
    List<PotionEffect> effects(String path, int duration) {
        List<PotionEffect> effects = new ArrayList<>();
        for (String entry : config().getStringList(path)) {
            String[] part = entry.trim().toLowerCase(Locale.ROOT).split(":");
            PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(part[0].replace(' ', '_')));
            int level;
            try {
                level = part.length > 1 ? Integer.parseInt(part[1].trim()) : 1;
            } catch (NumberFormatException e) {
                level = 0;
            }
            if (type == null || level < 1) {
                if (alerted.putIfAbsent("effect:" + entry, Long.MAX_VALUE) == null) plugin.getLogger().warning("[pylon.yml] 알 수 없는 효과: " + entry);
                continue;
            }
            effects.add(new PotionEffect(type, duration, level - 1, true, false, true));
        }
        return effects;
    }

    // ------------------------------------------------------------ 알림
    String nameOf(Player player) {
        Identity identity = families.identity(player.getUniqueId());
        return identity == null ? player.getName() : identity.name();
    }

    private void announce(PylonData pylon, String key, Var... vars) {
        FamilyData family = families.store().byName(pylon.family);
        if (family != null) announce(family, pylon, key, vars);
    }

    /** 가문 전체와 가문의 Discord 채널에 알림 */
    void announce(FamilyData family, PylonData pylon, String key, Var... vars) {
        Var all = Var.all(Var.all(vars), Var.text("family", pylon.family), Var.text("location", pylon.coordinates()), Var.text("world", pylon.world));
        alert(family, key, all);
    }

    private void event(PylonData pylon, PylonEvent.Type type, Player player) {
        PylonEvent event = new PylonEvent(view(pylon), type, player);
        Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(event));
    }

    // ------------------------------------------------------------ 가문 변경
    @Override
    public void merged(FamilyData kept, FamilyData absorbed) {
        for (PylonData pylon : pylons) if (pylon.family.equalsIgnoreCase(absorbed.familyName())) pylon.family = kept.familyName();
        synchronized (state) {
            Map<String, Integer> moved = state.gifts.remove(key(absorbed.familyName()));
            if (moved != null) moved.forEach((id, amount) -> state.gifts.computeIfAbsent(key(kept.familyName()), k -> new HashMap<>()).merge(id, amount, Integer::sum));
            state.scoutReadyAt.remove(key(absorbed.familyName()));
            state.logs.remove(key(absorbed.familyName()));
            state.lost.remove(key(absorbed.familyName()));
            state.owed.remove(key(absorbed.familyName()));
            state.muted.remove(key(absorbed.familyName()));
        }
        save();
    }

    @Override
    public void removed(FamilyData family) {
        for (PylonData pylon : of(family.familyName())) remove(pylon);
        synchronized (state) {
            state.gifts.remove(key(family.familyName()));
            state.logs.remove(key(family.familyName()));
            state.lost.remove(key(family.familyName()));
            state.owed.remove(key(family.familyName()));
            state.muted.remove(key(family.familyName()));
        }
        save();
    }

    public void shutdown() {
        recipe.restore();
        storage.shutdown();
        save();
    }

    public Collection<PylonData> pylons() { return pylons; }
}
