package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.gui.MenuWindow;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.darkforest.game.event.GameEndEvent;
import io.github.lumpq.snowlib.gui.SnowGui;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** 승리 조건을 확인하고, 승패가 정해지면 결과를 알린 뒤 게임을 끝냅니다. 설정은 team.yml의 game.victory */
public final class Victory {
    private final DarkforestImpl darkforest;
    private final GameService game;
    private volatile GameResult last;

    Victory(DarkforestImpl darkforest, GameService game) {
        this.darkforest = darkforest;
        this.game = game;
        this.last = latest();
    }

    private FileConfiguration config() { return game.config(); }
    private Duration duration(String path, String fallback) { return Durations.parse(config().getString("game.victory." + path, fallback), Duration.ZERO); }
    private Path history() { return darkforest.plugin().getDataFolder().toPath().resolve("game/history"); }
    static String key(String family) { return family.toLowerCase(Locale.ROOT); }

    // ------------------------------------------------------------ 확인
    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        if (!game.running() || game.paused()) return;
        GameState state = game.state();
        long now = System.currentTimeMillis();
        if (state.finished) { // 결과를 알린 뒤 기다리는 중. 서버를 껐다 켜도 이어서 끝냄
            if (state.stopAt > 0 && now >= state.stopAt) game.stop();
            return;
        }
        if (!config().getBoolean("game.victory.enabled", true)) return;
        List<FamilyData> alive = new ArrayList<>();
        Map<String, Integer> pylons = new HashMap<>();
        synchronized (game) {
            boolean changed = false;
            for (FamilyData family : darkforest.familyService().store().all()) {
                if (family.participantCount() == 0) continue;
                GameResult.Team team = state.team(family.familyName());
                changed |= team.members != family.participantCount();
                team.members = family.participantCount();
                int count = darkforest.pylonService() == null ? 0 : darkforest.pylonService().of(family.familyName()).size();
                pylons.put(key(family.familyName()), count);
                if (team.eliminatedAt == 0 && count == 0 && team.lost > 0 && config().getBoolean("game.victory.eliminate-without-pylon", false)) {
                    team.eliminatedAt = now;
                    changed = true;
                    game.notice().send(Bukkit.getOnlinePlayers(), "eliminated", Var.text("family", team.name));
                }
                if (team.eliminatedAt == 0) alive.add(family);
            }
            if (changed) game.save();
        }
        if (state.teams.size() < Math.max(2, config().getInt("game.victory.min-families", 2))) return; // 혼자 시작한 게임은 바로 이기지 않음
        if (alive.size() <= 1) {
            finish(alive.isEmpty() ? null : alive.getFirst(), GameEndEvent.Reason.LAST_FAMILY, pylons);
            return;
        }
        long limit = duration("time-limit", "0").toMillis();
        if (limit <= 0 || state.startedMillis <= 0) return;
        long left = state.startedMillis + limit - now;
        if (left > 0) {
            remind(state, left);
            return;
        }
        Comparator<GameResult.Team> ranking = ranking(pylons);
        List<FamilyData> order = new ArrayList<>(alive);
        order.sort(Comparator.comparing(family -> state.team(family.familyName()), ranking));
        boolean draw = ranking.compare(state.team(order.get(0).familyName()), state.team(order.get(1).familyName())) == 0;
        finish(draw ? null : order.getFirst(), GameEndEvent.Reason.TIME_LIMIT, pylons);
    }

    private Comparator<GameResult.Team> ranking(Map<String, Integer> pylons) {
        return GameResult.ranking(config().getStringList("game.victory.time-limit-ranking"), pylons);
    }

    private void remind(GameState state, long left) {
        for (String entry : config().getStringList("game.victory.time-limit-warnings")) {
            long at = Durations.parse(entry, Duration.ZERO).toMillis();
            if (at <= 0 || left > at || left < at - 5000 || !state.warned.add(entry)) continue;
            game.notice().send(Bukkit.getOnlinePlayers(), "time-left", Var.text("time", GameService.format(at)));
            game.save();
        }
    }

    // ------------------------------------------------------------ 결과
    private void finish(FamilyData winner, GameEndEvent.Reason reason, Map<String, Integer> pylons) {
        GameState state = game.state();
        GameResult result = new GameResult();
        synchronized (game) {
            if (state.finished) return;
            state.finished = true;
            state.stopAt = config().getBoolean("game.victory.auto-stop", true) ? System.currentTimeMillis() + Math.max(1000, duration("stop-delay", "30s").toMillis()) : 0;
            result.winner = winner == null ? "" : winner.familyName();
            result.reason = reason.name();
            result.startedAt = state.startedAt;
            result.endedAt = OffsetDateTime.now().toString();
            result.length = state.startedMillis <= 0 ? 0 : System.currentTimeMillis() - state.startedMillis;
            result.teams = GameResult.sorted(state.teams, result.winner, ranking(pylons));
            game.save();
        }
        last = result;
        String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json";
        Scheduler.runAsync(darkforest.plugin(), () -> new JsonFile<>(history().resolve(name), GameResult.class, GameResult::new, darkforest.plugin().getLogger()).save(result));
        Bukkit.getPluginManager().callEvent(new GameEndEvent(winner == null ? null : winner.familyName(), reason));

        String messageKey = winner == null ? "draw" : "victory";
        Var[] vars = {Var.text("family", result.winner), Var.text("members", winner == null ? "" : String.join(", ", winner.participants())),
                Var.text("time", GameService.format(result.length)), Var.text("stop", GameService.format(Math.max(0, state.stopAt - System.currentTimeMillis())))};
        game.notice().send(Bukkit.getOnlinePlayers(), messageKey, vars);
        String discord = game.notice().discord(messageKey, vars);
        for (FamilyData family : darkforest.familyService().store().all()) darkforest.familyService().notifyDiscord(family, discord);
        if (config().getBoolean("game.victory.discord-log", true) && darkforest.familyService().linked()) darkforest.auth().sendLog(discord + "\n" + summary(result));
        for (String command : config().getStringList("game.victory.commands")) {
            String line = command.replace("<family>", result.winner).strip();
            if (winner == null || line.isBlank()) continue;
            for (String text : line.contains("<player>") ? winner.participants().stream().map(this::minecraftName).map(player -> line.replace("<player>", player)).toList() : List.of(line)) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), text.startsWith("/") ? text.substring(1) : text);
            }
        }
        if (winner != null && config().getBoolean("game.victory.fireworks", true)) {
            for (Player player : darkforest.familyService().online(winner)) Scheduler.runEntity(darkforest.plugin(), player, () -> firework(player, 5));
        }
        if (config().getBoolean("game.victory.show-result", true)) {
            for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntityLater(darkforest.plugin(), player, () -> open(player), 60L);
        }
    }

    private String minecraftName(String name) {
        var identity = darkforest.familyService().identity(name);
        return identity == null ? name : identity.minecraftName();
    }

    static String summary(GameResult result) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < result.teams.size(); i++) {
            GameResult.Team team = result.teams.get(i);
            out.append(i + 1).append("위 ").append(team.name).append(": 파일런 파괴 ").append(team.destroyed).append(", 처치 ").append(team.kills)
                    .append(", 사망 ").append(team.deaths).append(team.fate().isEmpty() ? "" : " (" + team.fate() + ")").append('\n');
        }
        return out.toString().strip();
    }

    private void firework(Player player, int left) {
        if (left <= 0) return;
        player.getWorld().spawn(player.getLocation().add(0, 1, 0), Firework.class, firework -> {
            var meta = firework.getFireworkMeta();
            meta.setPower(1);
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.fromRGB(0x7fe0c8), Color.fromRGB(0xffd86b)).withFade(Color.WHITE).trail(true).build());
            firework.setFireworkMeta(meta);
        });
        Scheduler.runEntityLater(darkforest.plugin(), player, () -> firework(player, left - 1), 20L);
    }

    // ------------------------------------------------------------ 결과 창
    /** 가장 최근에 승패가 정해진 게임. 없으면 null */
    public GameResult last() { return last; }

    private GameResult latest() {
        if (!Files.isDirectory(history())) return null;
        try (Stream<Path> files = Files.list(history())) {
            Path newest = files.filter(path -> path.toString().endsWith(".json")).max(Comparator.comparing(path -> path.getFileName().toString())).orElse(null);
            return newest == null ? null : new JsonFile<>(newest, GameResult.class, () -> null, darkforest.plugin().getLogger()).load();
        } catch (IOException e) {
            darkforest.plugin().getLogger().warning("지난 게임 결과를 읽지 못했습니다: " + e.getMessage());
            return null;
        }
    }

    public void open(Player player) {
        GameResult result = last;
        ConfigurationSection s = config().getConfigurationSection("game.result-menu");
        if (result == null || s == null) {
            game.notice().send(player, "no-result");
            return;
        }
        MenuWindow window = new MenuWindow(darkforest, "team.yml");
        SnowGui gui = window.open(player, s, Var.text("family", result.winner), List.of(), "");
        ConfigurationSection header = s.getConfigurationSection("header");
        if (header != null && header.getBoolean("enabled", true)) {
            gui.set(header.getInt("slot", 4), window.icon(player, s.getConfigurationSection(result.winner.isEmpty() ? "header-draw" : "header"), Var.all(
                    Var.text("family", result.winner), Var.text("time", GameService.format(result.length)))));
        }
        int size = Math.clamp(s.getInt("rows", 5), 1, 6) * 9;
        int[] slots = s.getIntegerList("slots").stream().mapToInt(Integer::intValue).filter(slot -> slot >= 0 && slot < size).toArray();
        gui.paginate(() -> result.teams, slots, (viewer, team) -> {
            boolean won = team.name.equalsIgnoreCase(result.winner);
            return window.icon(viewer, s.getConfigurationSection(won ? "winner" : team.eliminated() ? "eliminated" : "survivor"), Var.all(
                    Var.text("rank", result.teams.indexOf(team) + 1), Var.text("family", team.name), Var.text("destroyed", team.destroyed), Var.text("lost", team.lost),
                    Var.text("kills", team.kills), Var.text("deaths", team.deaths), Var.text("members", team.members), Var.text("merged", team.mergedInto.isEmpty() ? "-" : team.mergedInto), Var.text("fate", team.fate())));
        }, (click, team) -> { });
        for (String button : List.of("previous", "next")) {
            int slot = s.getInt(button + ".slot", -1);
            if (slot < 0 || slot >= size) continue;
            if (button.equals("next")) gui.nextPage(slot, window.icon(player, s.getConfigurationSection(button), Var.all()));
            else gui.prevPage(slot, window.icon(player, s.getConfigurationSection(button), Var.all()));
        }
        gui.open(player);
    }
}
