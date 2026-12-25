package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyHook;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.FamilySpawn;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.darkforest.game.event.GameStateChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/** 팀 게임의 시작과 종료, 가문별 산개, 사망 후 접속 제한. 상태는 game/state.json에 저장합니다. */
public final class GameService implements FamilyHook {
    /** 다시 접속할 수 없는 사람 한 명 */
    public record Banned(UUID id, String name, boolean leader, long remaining, long total, int deaths) {}

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;
    private final Notice notice;
    private final Spread spread;
    private final JsonFile<GameState> file;
    private GameState state;
    private volatile boolean starting;

    public GameService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
        this.notice = new Notice(plugin, "game.messages");
        this.spread = new Spread(darkforest);
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("game/state.json"), GameState.class, GameState::new, plugin.getLogger());
        this.state = file.load().normalized();
        families.hook(this);
    }

    FileConfiguration config() { return plugin.getConfig(); }
    public Notice notice() { return notice; }
    public synchronized boolean running() { return state.running; }

    // ------------------------------------------------------------ 시작과 종료
    /** @return 안내할 결과. 산개 위치를 찾는 동안 기다림 */
    public CompletableFuture<FamilyService.Result> start() {
        if (!config().getBoolean("game.enabled", true)) return done(false, "팀 게임이 꺼져 있습니다 (team.yml game.enabled).");
        if (!families.enabled()) return done(false, "가문 시스템이 꺼져 있어 시작할 수 없습니다.");
        if (running() || starting) return done(false, "이미 게임이 진행 중입니다. 먼저 /darkforest stop 으로 끝내세요.");
        List<FamilyData> teams = families.store().all().stream().filter(family -> family.participantCount() > 0).toList();
        int minimum = Math.max(1, config().getInt("game.start.min-families", 1));
        if (teams.size() < minimum) return done(false, "구성원이 있는 가문이 " + minimum + "개 이상 필요합니다. 현재 " + teams.size() + "개");
        World world = spread.world();
        if (world == null) return done(false, "team.yml 의 spread.world 월드가 없습니다.");
        starting = true;
        notice.send(Bukkit.getOnlinePlayers(), "starting");
        return spread.find(world, teams.size(), List.of()).handle((locations, error) -> {
            try {
                if (error != null) {
                    plugin.getLogger().log(Level.WARNING, "산개 위치를 찾지 못했습니다.", error);
                    return new FamilyService.Result(false, "게임을 시작하지 못했습니다: " + (error.getCause() == null ? error : error.getCause()).getMessage());
                }
                begin(teams, locations);
                return new FamilyService.Result(true, "게임을 시작했습니다. 가문 " + teams.size() + "개를 산개했습니다.");
            } finally {
                starting = false;
            }
        });
    }

    private void begin(List<FamilyData> teams, List<Location> locations) {
        if (config().getBoolean("game.start.reset-previous", true) && darkforest.pylonService() != null) darkforest.pylonService().reset();
        synchronized (this) {
            boolean keepDeaths = !config().getBoolean("game.start.reset-previous", true);
            GameState next = new GameState();
            if (keepDeaths) next.deaths = state.deaths;
            next.running = true;
            next.startedAt = OffsetDateTime.now().toString();
            state = next;
            save();
        }
        for (int i = 0; i < teams.size(); i++) families.setSpawn(teams.get(i).familyName(), FamilySpawn.of(locations.get(i)));
        event(true);
        for (FamilyData team : teams) {
            FamilyData current = families.store().byName(team.familyName());
            if (current != null) for (Player player : families.online(current)) place(player, current, true);
        }
        notice.send(Bukkit.getOnlinePlayers(), "started");
    }

    public FamilyService.Result stop() {
        synchronized (this) {
            if (!state.running) return new FamilyService.Result(false, "진행 중인 게임이 없습니다.");
            state.running = false;
            if (config().getBoolean("game.stop.clear-death-bans", true)) state.deaths.values().forEach(death -> death.until = 0);
            save();
        }
        event(false);
        notice.send(Bukkit.getOnlinePlayers(), "stopped");
        return new FamilyService.Result(true, "게임을 끝냈습니다.");
    }

    private void event(boolean running) {
        Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(new GameStateChangeEvent(running)));
    }

    private static CompletableFuture<FamilyService.Result> done(boolean ok, String message) {
        return CompletableFuture.completedFuture(new FamilyService.Result(ok, message));
    }

    // ------------------------------------------------------------ 산개
    /** 접속한 플레이어가 이번 게임에서 아직 옮겨지지 않았으면 가문 위치로 보냄 */
    void joined(Player player) {
        if (!running()) return;
        FamilyData family = families.familyOf(player.getUniqueId());
        if (family == null) return;
        boolean placed;
        synchronized (this) {
            placed = state.placed.contains(player.getUniqueId().toString());
        }
        if (placed) {
            respawnAt(player, family);
            supply(player, family);
            return;
        }
        if (family.spawn() != null && family.spawn().location() != null) {
            place(player, family, false);
            return;
        }
        // 게임을 시작한 뒤 만든 가문
        List<Location> taken = new ArrayList<>();
        for (FamilyData other : families.store().all()) if (other.spawn() != null && other.spawn().location() != null) taken.add(other.spawn().location());
        spread.find(spread.world(), 1, taken).whenComplete((locations, error) -> {
            if (error != null) {
                plugin.getLogger().log(Level.WARNING, "가문 위치를 정하지 못했습니다: " + family.familyName(), error);
                return;
            }
            families.setSpawn(family.familyName(), FamilySpawn.of(locations.getFirst()));
            FamilyData current = families.store().byName(family.familyName());
            if (current != null) place(player, current, false);
        });
    }

    /** 가문 위치로 옮기고 부활 위치를 지정. 리더에게는 시작 파일런을 줌 */
    public void place(Player player, FamilyData family, boolean start) {
        Location center = family.spawn() == null ? null : family.spawn().location();
        if (center == null) return;
        synchronized (this) {
            state.placed.add(player.getUniqueId().toString());
            save();
        }
        double radius = Math.max(0, config().getDouble("game.spread.member-radius", 4));
        double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
        double distance = family.isLeader(nameOf(player)) ? 0 : radius * Math.sqrt(ThreadLocalRandom.current().nextDouble());
        spread.surface(center.getWorld(), center.getX() + Math.cos(angle) * distance, center.getZ() + Math.sin(angle) * distance)
                .exceptionally(error -> null)
                .thenAccept(found -> Scheduler.runEntity(plugin, player, () -> {
                    if (start && config().getBoolean("game.start.clear-inventory", false)) player.getInventory().clear();
                    if (start && config().getBoolean("game.start.heal", true) && !player.isDead()) {
                        player.setHealth(java.util.Objects.requireNonNull(player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH)).getValue());
                        player.setFoodLevel(20);
                    }
                    Scheduler.teleport(plugin, player, found == null ? center : found);
                    respawnAt(player, family);
                    supply(player, family);
                    notice.send(player, "placed", Var.text("family", family.familyName()));
                }));
    }

    private String nameOf(Player player) {
        Identity identity = families.identity(player.getUniqueId());
        return identity == null ? player.getName() : identity.name();
    }

    void respawnAt(Player player, FamilyData family) {
        Location spawn = spawn(family);
        if (spawn != null) player.setRespawnLocation(spawn, true);
    }

    /** 부활할 위치. 가문 위치에서 부활하지 않도록 설정했으면 null */
    Location spawn(FamilyData family) {
        if (!running() || family == null || family.spawn() == null || !config().getBoolean("game.respawn.at-family-spawn", true)) return null;
        return family.spawn().location();
    }

    private void supply(Player player, FamilyData family) {
        if (darkforest.pylonService() == null || !family.isLeader(nameOf(player))) return;
        int amount = Math.max(0, config().getInt("game.start.leader-pylons", 1));
        synchronized (this) {
            if (amount == 0 || !state.supplied.add(key(family.familyName()))) return;
            save();
        }
        darkforest.pylonService().give(player, amount);
    }

    // ------------------------------------------------------------ 사망
    private boolean deathBans() {
        return config().getBoolean("game.death-ban.enabled", true) && (running() || !config().getBoolean("game.death-ban.only-during-game", true));
    }

    /** @param avatar 접속 종료 아바타가 죽었는지 */
    void died(UUID id, boolean avatar) {
        if (!deathBans()) return;
        if (avatar && !config().getBoolean("game.death-ban.include-avatar", true)) return;
        FamilyData family = families.familyOf(id);
        Identity identity = families.identity(id);
        boolean leader = family != null && identity != null && family.isLeader(identity.name());
        String role = family == null ? "no-family" : leader ? "leader" : "member";
        long length = duration("game.death-ban.duration." + role);
        GameState.Death death;
        synchronized (this) {
            death = state.deaths.computeIfAbsent(id.toString(), ignored -> new GameState.Death());
            if (!avatar && death.pendingAvatarDeath) { // 아바타가 죽은 결과로 접속하면서 죽는 것은 이미 셈
                death.pendingAvatarDeath = false;
                save();
                return;
            }
            death.pendingAvatarDeath = avatar;
            if (length <= 0) return;
            death.name = identity == null ? id.toString() : identity.name();
            death.leader = leader;
            death.total = length;
            death.until = System.currentTimeMillis() + length;
            death.deaths++;
            save();
        }
        Var[] vars = {Var.text("player", death.name), Var.text("time", format(length)), Var.text("family", family == null ? "" : family.familyName())};
        if (family != null) {
            notice.send(families.online(family), leader ? "leader-died" : "member-died", vars);
            families.notifyDiscord(family, notice.discord(leader ? "leader-died" : "member-died", vars));
        }
        Player player = avatar ? null : Bukkit.getPlayer(id);
        if (player != null) Scheduler.runPlayerLater(plugin, player, () -> {
            if (remaining(id) > 0) darkforest.platform().kick(player, kickMessage(id));
        }, Math.max(1, config().getLong("game.death-ban.kick-delay-ticks", 60)));
    }

    public synchronized long remaining(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        return death == null ? 0 : Math.max(0, death.until - System.currentTimeMillis());
    }

    public synchronized int deaths(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        return death == null ? 0 : death.deaths;
    }

    String kickMessage(UUID id) {
        return notice.text("banned", Var.text("time", format(remaining(id))));
    }

    /** 접속이 제한된 가문 구성원. 남은 시간이 짧은 순서 */
    public List<Banned> banned(FamilyData family) {
        List<Banned> out = new ArrayList<>();
        for (String name : family.participants()) {
            Identity identity = families.identity(name);
            if (identity == null) continue;
            long remaining = remaining(identity.uniqueId());
            if (remaining <= 0) continue;
            synchronized (this) {
                GameState.Death death = state.deaths.get(identity.uniqueId().toString());
                out.add(new Banned(identity.uniqueId(), identity.name(), death.leader, remaining, death.total, death.deaths));
            }
        }
        out.sort(Comparator.comparingLong(Banned::remaining));
        return out;
    }

    /** 접속 제한을 바로 풂. 죽은 횟수는 유지 */
    public synchronized boolean revive(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        if (death == null || death.until <= System.currentTimeMillis()) return false;
        death.until = 0;
        return save();
    }

    private long duration(String path) {
        return io.github.lumpq.darkforest.core.game.nether.Durations.parse(config().getString(path, "0"), java.time.Duration.ZERO).toMillis();
    }

    public static String format(long millis) {
        long seconds = (millis + 999) / 1000;
        StringBuilder out = new StringBuilder();
        if (seconds >= 86400) out.append(seconds / 86400).append("일 ");
        if (seconds % 86400 >= 3600) out.append(seconds % 86400 / 3600).append("시간 ");
        if (seconds % 3600 >= 60) out.append(seconds % 3600 / 60).append("분 ");
        if (seconds < 3600 && (seconds % 60 > 0 || out.isEmpty())) out.append(seconds % 60).append("초");
        return out.toString().trim();
    }

    // ------------------------------------------------------------ 가문 변경
    @Override
    public void merged(FamilyData kept, FamilyData absorbed) {
        for (Player player : families.online(kept)) Scheduler.runEntity(plugin, player, () -> respawnAt(player, kept));
    }

    @Override public void removed(FamilyData family) { }

    private static String key(String family) { return family.toLowerCase(Locale.ROOT); }

    private boolean save() { return file.save(state); }
}
