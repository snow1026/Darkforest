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
import io.github.lumpq.darkforest.game.event.GamePauseEvent;
import io.github.lumpq.darkforest.game.event.GameStateChangeEvent;
import io.github.lumpq.snowlib.Snow;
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
    private final Victory victory;

    public GameService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = darkforest.familyService();
        this.notice = new Notice(plugin, "game.messages");
        this.spread = new Spread(darkforest);
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("game/state.json"), GameState.class, GameState::new, plugin.getLogger());
        this.state = file.load().normalized();
        this.victory = new Victory(darkforest, this);
        families.hook(this);
    }

    FileConfiguration config() { return plugin.getConfig(); }
    public Notice notice() { return notice; }
    public Victory victory() { return victory; }
    synchronized GameState state() { return state; }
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
        return spread.find(world, teams.size(), List.of())
                .thenCompose(locations -> backup().thenCompose(ignored -> global(() -> begin(teams, locations))))
                .handle((ignored, error) -> {
                    starting = false;
                    if (error == null) return new FamilyService.Result(true, "게임을 시작했습니다. 가문 " + teams.size() + "개를 산개했습니다.");
                    plugin.getLogger().log(Level.WARNING, "게임을 시작하지 못했습니다.", error);
                    return new FamilyService.Result(false, "게임을 시작하지 못했습니다: " + (error.getCause() == null ? error : error.getCause()).getMessage());
                });
    }

    /** 지난 게임의 파일런과 창고를 지우기 전에 백업. 만들지 못하면 되돌릴 수 없으므로 게임을 시작하지 않음 */
    private CompletableFuture<?> backup() {
        if (darkforest.backups() == null) return CompletableFuture.completedFuture(null);
        return darkforest.backups().gameChanged().exceptionallyCompose(error -> CompletableFuture.failedFuture(new IllegalStateException(
                "시작 전 백업을 만들지 못했습니다. 디스크 용량을 확인하거나 config.yml 의 backup.on-game-change 를 끄세요.", error)));
    }

    /** 백업은 다른 스레드에서 끝나므로 전역 스레드로 돌아와서 실행 */
    private CompletableFuture<Void> global(Runnable action) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        Scheduler.runGlobal(plugin, () -> {
            try {
                action.run();
                result.complete(null);
            } catch (RuntimeException e) {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    private void begin(List<FamilyData> teams, List<Location> locations) {
        if (config().getBoolean("game.start.reset-previous", true) && darkforest.pylonService() != null) darkforest.pylonService().reset();
        synchronized (this) {
            boolean keepDeaths = !config().getBoolean("game.start.reset-previous", true);
            GameState next = new GameState();
            if (keepDeaths) next.deaths = state.deaths;
            next.running = true;
            next.startedAt = OffsetDateTime.now().toString();
            next.startedMillis = System.currentTimeMillis();
            for (FamilyData team : teams) next.team(team.familyName()).members = team.participantCount();
            if (darkforest.pylonService() != null) for (var pylon : darkforest.pylonService().all()) next.settled.add(key(pylon.family()));
            state = next;
            save();
        }
        if (darkforest.records() != null) darkforest.records().newGame();
        for (int i = 0; i < teams.size(); i++) families.setSpawn(teams.get(i).familyName(), FamilySpawn.of(locations.get(i)));
        event(true);
        for (FamilyData team : teams) {
            FamilyData current = families.store().byName(team.familyName());
            if (current != null) for (Player player : families.online(current)) place(player, current, true);
        }
        notice.send(Bukkit.getOnlinePlayers(), "started");
    }

    // ------------------------------------------------------------ 일시정지
    public synchronized boolean paused() { return state.running && state.pausedAt > 0; }

    /** 게임 안의 시각. 멈춘 동안에는 흐르지 않음 */
    public synchronized long clock() { return paused() ? state.pausedAt : System.currentTimeMillis(); }

    Var pauseVars() {
        synchronized (this) {
            return Var.all(Var.text("reason", state.pauseReason.isBlank() ? "관리자가 멈춤" : state.pauseReason), Var.text("time", format(state.pausedAt == 0 ? 0 : System.currentTimeMillis() - state.pausedAt)));
        }
    }

    public FamilyService.Result pause(String reason) {
        synchronized (this) {
            if (!state.running) return new FamilyService.Result(false, "진행 중인 게임이 없습니다.");
            if (state.pausedAt > 0) return new FamilyService.Result(false, "이미 멈춰 있습니다. 다시 시작: /darkforest resume");
            state.pausedAt = System.currentTimeMillis();
            state.pauseReason = reason == null ? "" : reason.strip();
            save();
        }
        announce("paused", pauseVars());
        pauseEvent(true);
        return new FamilyService.Result(true, "게임을 멈췄습니다. 사망 제한, 제한 시간, 대기 시간이 함께 멈춥니다.");
    }

    public FamilyService.Result resume() {
        Var vars = pauseVars();
        long from;
        long length;
        synchronized (this) {
            if (!paused()) return new FamilyService.Result(false, "멈춘 게임이 없습니다.");
            from = state.pausedAt;
            length = Math.max(0, System.currentTimeMillis() - from);
            for (GameState.Death death : state.deaths.values()) if (death.until > from) death.until += length;
            if (state.startedMillis > 0) state.startedMillis += length;
            if (state.stopAt > 0) state.stopAt += length;
            state.pausedAt = 0;
            state.pauseReason = "";
            save();
        }
        if (darkforest.pylonService() != null) darkforest.pylonService().delay(from, length);
        if (darkforest.itemRules() != null) darkforest.itemRules().delay(from, length);
        announce("resumed", vars);
        pauseEvent(false);
        return new FamilyService.Result(true, "게임을 다시 시작했습니다. 멈춰 있던 시간: " + format(length));
    }

    private void announce(String key, Var vars) {
        notice.send(Bukkit.getOnlinePlayers(), key, vars);
        String discord = notice.discord(key, vars);
        for (FamilyData family : families.store().all()) families.notifyDiscord(family, discord);
    }

    /** 백업에서 되돌린 가문을 다시 참가 중으로 표시 */
    public void reinstate(String familyName) {
        synchronized (this) {
            if (!state.running) return;
            GameResult.Team team = state.team(familyName);
            team.eliminatedAt = 0;
            team.mergedInto = "";
            team.ruined = false;
            save();
        }
        if (pylonRules() && !darkforest.pylonService().of(familyName).isEmpty()) pylonPlaced(familyName);
    }

    public FamilyService.Result stop() {
        synchronized (this) {
            if (!state.running) return new FamilyService.Result(false, "진행 중인 게임이 없습니다.");
            state.running = false;
            state.pausedAt = 0;
            state.pauseReason = "";
            if (config().getBoolean("game.stop.clear-death-bans", true)) state.deaths.values().forEach(death -> {
                death.until = 0;
                death.waitPylon = false;
            });
            save();
        }
        event(false);
        notice.send(Bukkit.getOnlinePlayers(), "stopped");
        if (darkforest.backups() != null) darkforest.backups().gameChanged();
        return new FamilyService.Result(true, "게임을 끝냈습니다.");
    }

    private void pauseEvent(boolean paused) {
        Scheduler.runGlobal(plugin, () -> Bukkit.getPluginManager().callEvent(new GamePauseEvent(paused)));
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
            arrive(player, 0);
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

    /** 죽어서 접속하지 못하다가 돌아온 사람을 메인 파일런 근처로 옮김. 아직 죽어 있거나 아바타의 죽음을 처리하는 중이면 기다림 */
    private void arrive(Player player, int tries) {
        synchronized (this) {
            GameState.Death death = state.deaths.get(player.getUniqueId().toString());
            if (death == null || !death.returning || barred(player.getUniqueId())) return;
            if ((player.isDead() || death.pendingAvatarDeath) && tries < 30) {
                Scheduler.runPlayerLater(plugin, player, () -> arrive(player, tries + 1), 10L);
                return;
            }
        }
        FamilyData family = families.familyOf(player.getUniqueId());
        Location pylon = firstPylon(family);
        CompletableFuture<Location> near = pylon == null ? CompletableFuture.completedFuture(null) : spread.nearLater(pylon, pylonRadius());
        near.exceptionally(error -> null).thenAccept(found -> {
            Location home = found == null ? spawn(family) : found;
            Scheduler.runEntity(plugin, player, () -> {
                if (!player.isOnline() || !arrived(player.getUniqueId()) || home == null) return;
                Scheduler.teleport(plugin, player, home);
            });
        });
    }

    /** @return 이번에 처음 돌아온 것이면 true */
    synchronized boolean arrived(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        if (death == null || !death.returning || barred(id)) return false;
        death.returning = false;
        save();
        return true;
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
        Location pylon = firstPylon(family);
        if (pylon == null) {
            Location spawn = spawn(family);
            if (spawn != null) player.setRespawnLocation(spawn, true);
            return;
        }
        spread.nearLater(pylon, pylonRadius()).whenComplete((found, error) -> {
            if (error != null) plugin.getLogger().log(Level.WARNING, "파일런 근처의 부활 위치를 찾지 못했습니다: " + family.familyName(), error);
            Location home = found == null ? spawn(family) : found;
            if (home != null) Scheduler.runEntity(plugin, player, () -> player.setRespawnLocation(home, true));
        });
    }

    private int pylonRadius() { return Math.clamp(config().getInt("game.respawn.pylon-radius", 8), 1, 32); }

    /** 메인 파일런(남은 것 중 가장 먼저 설치한 것)의 위치. 파일런에서 부활하지 않거나 남은 파일런이 없으면 null */
    private Location firstPylon(FamilyData family) {
        if (!running() || family == null || !pylonRules() || !config().getBoolean("game.respawn.at-first-pylon", true)) return null;
        var main = darkforest.pylonService().main(family.familyName());
        return main == null ? null : main.location();
    }

    /** 부활하는 순간의 위치. 파일런 근처, 가문 위치 순서로 찾으며 둘 다 아니면 null. Folia에서는 이 이벤트가 없어 미리 지정한 위치를 사용 */
    Location home(FamilyData family) {
        Location pylon = Snow.get().platform().isFolia() ? null : firstPylon(family);
        Location near = pylon == null ? null : spread.near(pylon, pylonRadius());
        return near == null ? spawn(family) : near;
    }

    private boolean pylonRules() { return darkforest.pylonService() != null && config().getBoolean("pylon.enabled", true); }

    private boolean hasPylon(FamilyData family) { return !darkforest.pylonService().of(family.familyName()).isEmpty(); }

    /** 파일런을 설치했을 때 호출. 파일런을 기다리던 구성원이 다시 접속할 수 있게 함 */
    public void pylonPlaced(String familyName) {
        FamilyData family = families.store().byName(familyName);
        if (family == null) return;
        List<UUID> members = family.participants().stream().map(families::identity).filter(java.util.Objects::nonNull).map(Identity::uniqueId).toList();
        List<String> waiting = new ArrayList<>();
        synchronized (this) {
            if (!state.running) return;
            state.settled.add(key(familyName));
            state.bare.remove(key(familyName));
            for (UUID id : members) {
                GameState.Death death = state.deaths.get(id.toString());
                if (death == null || !death.waitPylon) continue;
                death.waitPylon = false;
                waiting.add(death.name);
            }
            save();
        }
        pylonsChanged(familyName);
        if (waiting.isEmpty()) return;
        Var[] vars = {Var.text("players", String.join(", ", waiting)), Var.text("family", family.familyName())};
        notice.send(families.online(family), "pylon-restored", vars);
        families.notifyDiscord(family, notice.discord("pylon-restored", vars));
    }

    /** 가문의 첫 번째 파일런이 바뀌었을 수 있으므로 부활 위치를 다시 지정 */
    public void pylonsChanged(String familyName) {
        FamilyData family = families.store().byName(familyName);
        if (!running() || family == null) return;
        for (Player player : families.online(family)) Scheduler.runEntity(plugin, player, () -> respawnAt(player, family));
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

    /** 아바타가 죽은 결과로 접속하면서 죽는 경우. 이미 센 죽음 */
    synchronized boolean awaitingAvatarDeath(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        return death != null && death.pendingAvatarDeath;
    }

    /** 지금 리더가 죽으면 가문이 사라지는지. 파일런을 아직 설치하지 않았거나 모두 사라진 동안 */
    private boolean ruins(FamilyData family) {
        if (!running() || !config().getBoolean("game.ruin.enabled", true) || !pylonRules() || hasPylon(family)) return false;
        synchronized (this) {
            return !state.finished && (state.settled.contains(key(family.familyName())) || !config().getBoolean("game.ruin.only-after-first-pylon", false));
        }
    }

    // ------------------------------------------------------------ 파일런 없이 버틴 시간
    private long bareTick;
    private long bareSaved;

    /** 파일런 없이 보낼 수 있는 시간. 0이면 제한 없음 */
    private long bareLimit() { return duration("game.ruin.without-pylon.limit"); }

    /** 1초마다 호출. 구성원이 접속해 있는 동안 파일런 없이 보낸 시간을 세고, 제한을 넘기면 가문을 없앰 */
    public void tickBare() {
        long now = System.currentTimeMillis();
        long passed = Math.clamp(now - bareTick, 0, 5000); // 서버가 꺼져 있던 시간은 세지 않음
        bareTick = now;
        long limit = bareLimit();
        if (!running() || paused() || limit <= 0) return;
        boolean offline = config().getBoolean("game.ruin.without-pylon.count-offline", false);
        List<Long> warnings = config().getStringList("game.ruin.without-pylon.warnings").stream()
                .map(text -> io.github.lumpq.darkforest.core.game.nether.Durations.parse(text, java.time.Duration.ZERO).toMillis()).toList();
        for (FamilyData family : families.store().all()) {
            if (family.participantCount() == 0 || !ruins(family)) continue;
            List<Player> online = families.online(family);
            if (online.isEmpty() && !offline) continue;
            Long before;
            long after;
            synchronized (this) {
                before = state.bare.get(key(family.familyName()));
                after = (before == null ? 0 : before) + passed;
                if (after >= limit) state.bare.remove(key(family.familyName()));
                else state.bare.put(key(family.familyName()), after);
            }
            if (after >= limit) {
                ruin(family, family.leader() == null ? "-" : family.leader(), "ruined-no-pylon", format(limit));
                continue;
            }
            long left = limit - after;
            long leftBefore = before == null ? Long.MAX_VALUE : limit - before;
            boolean warn = before == null || warnings.stream().anyMatch(at -> at > 0 && at < limit && leftBefore > at && left <= at);
            if (!warn) continue;
            Var[] vars = {Var.text("time", format(before == null ? limit : left)), Var.text("family", family.familyName())};
            notice.send(online, "no-pylon", vars);
            families.notifyDiscord(family, notice.discord("no-pylon", vars));
        }
        if (now - bareSaved < 15_000) return;
        bareSaved = now;
        synchronized (this) {
            if (!state.bare.isEmpty()) save();
        }
    }

    /** 가문을 삭제함. 구성원은 다른 가문에 뽑혀야 다시 참여할 수 있음 */
    private void ruin(FamilyData fallen, String leader, String key, String time) {
        List<Player> online = families.online(fallen);
        Scheduler.runAsync(plugin, () -> {
            count(fallen.familyName(), team -> team.ruined = true);
            FamilyService.Result result = families.remove(fallen.familyName());
            if (!result.ok()) {
                plugin.getLogger().warning("파멸한 가문을 삭제하지 못했습니다 (" + fallen.familyName() + "): " + result.message());
                return;
            }
            Var[] vars = {Var.text("family", fallen.familyName()), Var.text("player", leader), Var.text("time", time), Var.text("members", String.join(", ", fallen.participants()))};
            notice.send(Bukkit.getOnlinePlayers(), key, vars);
            String message = notice.discord(key, vars);
            for (FamilyData family : families.store().all()) families.notifyDiscord(family, message);
            if (families.linked()) darkforest.auth().sendLog(message);
            if (!families.requiresMembership()) return;
            boolean ops = io.github.lumpq.darkforest.core.family.FamilySettings.from(config()).bypassOps();
            for (Player player : online) Scheduler.runPlayerLater(plugin, player, () -> {
                if (families.familyOf(player.getUniqueId()) == null && !(ops && player.isOp())) darkforest.platform().kick(player, notice.text("ruined-kick", vars));
            }, Math.max(1, config().getLong("game.death-ban.kick-delay-ticks", 60)));
        });
    }

    /** @param avatar 접속 종료 아바타가 죽었는지 */
    void died(UUID id, boolean avatar) {
        if (avatar && !config().getBoolean("game.death-ban.include-avatar", true)) return;
        FamilyData family = families.familyOf(id);
        Identity identity = families.identity(id);
        boolean leader = family != null && identity != null && family.isLeader(identity.name());
        boolean ruin = leader && !(!avatar && awaitingAvatarDeath(id)) && ruins(family);
        if (ruin) ruin(family, identity.name(), "ruined", "");
        if (!deathBans()) return;
        // 리더까지 막으면 파일런을 설치할 사람이 없으므로 구성원만 기다림
        boolean wait = family != null && !leader && running() && config().getBoolean("game.death-ban.wait-for-pylon", true) && pylonRules() && !hasPylon(family);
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
            if (length <= 0 && !wait) {
                save();
                return;
            }
            death.name = identity == null ? id.toString() : identity.name();
            death.leader = leader;
            death.waitPylon = wait;
            death.total = Math.max(0, length);
            death.until = length <= 0 ? 0 : clock() + length;
            death.deaths++;
            death.returning = true;
            save();
        }
        Var[] vars = {Var.text("player", death.name), Var.text("time", format(length)), Var.text("family", family == null ? "" : family.familyName())};
        if (family != null && !ruin) {
            String key = leader ? "leader-died" : wait ? "member-died-no-pylon" : "member-died";
            notice.send(families.online(family), key, vars);
            families.notifyDiscord(family, notice.discord(key, vars));
        }
        Player player = avatar ? null : Bukkit.getPlayer(id);
        if (player != null) Scheduler.runPlayerLater(plugin, player, () -> {
            if (barred(id)) darkforest.platform().kick(player, kickMessage(id));
        }, config().getBoolean("game.death-ban.instant", true) ? 1 : Math.max(1, config().getLong("game.death-ban.kick-delay-ticks", 60)));
    }

    public synchronized long remaining(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        return death == null ? 0 : Math.max(0, death.until - clock());
    }

    public synchronized int deaths(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        return death == null ? 0 : death.deaths;
    }

    /** 죽어서 접속할 수 없는지. 남은 시간이 있거나 가문의 파일런을 기다리는 중 */
    public boolean barred(UUID id) { return remaining(id) > 0 || waitingForPylon(id); }

    /** 파일런이 없을 때 죽어서 다시 설치되기를 기다리는지. 그사이 리더가 되거나 파일런이 있는 가문으로 옮기면 풀림 */
    public boolean waitingForPylon(UUID id) {
        synchronized (this) {
            GameState.Death death = state.deaths.get(id.toString());
            if (death == null || !death.waitPylon || !state.running) return false;
        }
        if (!config().getBoolean("game.death-ban.wait-for-pylon", true) || !pylonRules()) return false;
        FamilyData family = families.familyOf(id);
        return family != null && !families.isLeader(id) && !hasPylon(family);
    }

    String kickMessage(UUID id) {
        return notice.text(waitingForPylon(id) ? "banned-no-pylon" : "banned", Var.text("time", format(remaining(id))));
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

    /** 가문과 관계없이 접속이 제한된 모든 사람. 관리자 화면에서 사용 */
    public List<Banned> banned() {
        long now = clock();
        List<java.util.Map.Entry<String, GameState.Death>> entries;
        synchronized (this) {
            entries = List.copyOf(state.deaths.entrySet());
        }
        return entries.stream().filter(entry -> barred(UUID.fromString(entry.getKey())))
                .map(entry -> new Banned(UUID.fromString(entry.getKey()), entry.getValue().name, entry.getValue().leader, Math.max(0, entry.getValue().until - now), entry.getValue().total, entry.getValue().deaths))
                .sorted(Comparator.comparingLong(Banned::remaining)).toList();
    }

    /** 접속 제한을 바로 풂. 죽은 횟수는 유지 */
    public synchronized boolean revive(UUID id) {
        GameState.Death death = state.deaths.get(id.toString());
        if (death == null || death.until <= clock() && !death.waitPylon) return false;
        death.until = 0;
        death.waitPylon = false;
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
    /** 결과에 쓰는 기록. 게임 중이 아니거나 승패가 정해진 뒤에는 세지 않음 */
    public void count(String family, java.util.function.Consumer<GameResult.Team> change) {
        synchronized (this) {
            if (!state.running || state.finished || family == null) return;
            change.accept(state.team(family));
            save();
        }
    }

    public void pylonDestroyed(String attacker, String victim) {
        count(attacker, team -> team.destroyed++);
        count(victim, team -> team.lost++);
    }

    /** 다른 가문의 플레이어를 죽였을 때 처치로 셈 */
    void killed(UUID victim, Player killer) {
        FamilyData lost = families.familyOf(victim);
        FamilyData won = killer == null ? null : families.familyOf(killer.getUniqueId());
        if (lost != null) count(lost.familyName(), team -> team.deaths++);
        if (won != null && (lost == null || !won.familyName().equalsIgnoreCase(lost.familyName()))) count(won.familyName(), team -> team.kills++);
    }

    @Override
    public void merged(FamilyData kept, FamilyData absorbed) {
        synchronized (this) {
            state.bare.remove(key(absorbed.familyName()));
        }
        count(absorbed.familyName(), team -> {
            team.mergedInto = kept.familyName();
            team.eliminatedAt = System.currentTimeMillis();
        });
        for (Player player : families.online(kept)) Scheduler.runEntity(plugin, player, () -> respawnAt(player, kept));
    }

    @Override
    public void removed(FamilyData family) {
        synchronized (this) {
            state.bare.remove(key(family.familyName()));
        }
        count(family.familyName(), team -> team.eliminatedAt = System.currentTimeMillis());
    }

    private static String key(String family) { return family.toLowerCase(Locale.ROOT); }

    synchronized boolean save() { return file.save(state); }
}
