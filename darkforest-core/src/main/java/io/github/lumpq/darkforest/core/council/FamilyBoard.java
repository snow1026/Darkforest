package io.github.lumpq.darkforest.core.council;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.pylon.LastStand;
import io.github.lumpq.darkforest.core.pylon.PylonData;
import io.github.lumpq.darkforest.core.pylon.PylonService;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.util.JsonFile;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 가문의 Discord 채널에 고정해 두는 현황판입니다. 글 하나를 계속 고치며, 내용이 바뀌었을 때만 Discord에 보냅니다. 남은 시간은
 * Discord가 스스로 줄여서 보여 주는 형식으로 적습니다. 설정은 team.yml 의 family.board
 */
public final class FamilyBoard {
    /** 가문의 글이 있는 곳 */
    static final class Place {
        String channelId = "";
        String messageId = "";
    }

    private static final class State {
        Map<String, Place> boards = new HashMap<>();
    }

    private final DarkforestImpl darkforest;
    private final FamilyService families;
    private final JsonFile<State> file;
    private final State state;
    /** 마지막으로 보낸 내용 */
    private final Map<String, String> sent = new HashMap<>();
    /** Discord의 답을 기다리는 가문 */
    private final java.util.Set<String> pending = new java.util.HashSet<>();
    private long nextAt;

    public FamilyBoard(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.families = darkforest.familyService();
        this.file = new JsonFile<>(darkforest.plugin().getDataFolder().toPath().resolve("info/boards.json"), State.class, State::new, darkforest.plugin().getLogger());
        this.state = file.load();
        if (state.boards == null) state.boards = new HashMap<>();
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }
    private static String key(String family) { return family.toLowerCase(Locale.ROOT); }

    /** 봇이 연결되면 모든 현황판을 다시 확인 */
    public synchronized void botReady() {
        sent.clear();
        pending.clear();
        nextAt = System.currentTimeMillis() + 5000;
    }

    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        long now = System.currentTimeMillis();
        synchronized (this) {
            if (now < nextAt) return;
            nextAt = now + Math.max(10_000, Durations.parse(config().getString("family.board.interval", "30s"), Duration.ofSeconds(30)).toMillis());
        }
        if (!config().getBoolean("family.board.enabled", true) || !families.enabled() || !families.linked() || darkforest.auth() == null || !darkforest.auth().botConnected()) return;
        for (FamilyData family : families.store().all()) {
            if (family.discordTextChannelId().isBlank()) continue;
            String text = render(family);
            Place place;
            synchronized (this) {
                if (pending.contains(key(family.familyName()))) continue;
                String before = sent.put(key(family.familyName()), family.discordTextChannelId() + "\n" + text);
                if ((family.discordTextChannelId() + "\n" + text).equals(before)) continue;
                pending.add(key(family.familyName()));
                place = state.boards.computeIfAbsent(key(family.familyName()), ignored -> new Place());
            }
            darkforest.auth().postBoard(family, place.channelId, place.messageId, text(config().getString("family.board.title", "<family> 가문 현황"), "family", family.familyName()), text, message -> {
                synchronized (this) {
                    pending.remove(key(family.familyName()));
                    if (message == null) sent.remove(key(family.familyName())); // 실패했으면 다음에 다시 시도
                    else {
                        place.channelId = family.discordTextChannelId();
                        place.messageId = message;
                        file.save(state);
                    }
                }
            });
        }
    }

    // ------------------------------------------------------------ 내용
    /** 템플릿의 &lt;이름&gt; 을 값으로 바꿈. 이름과 값을 번갈아 적음 */
    static String text(String template, Object... values) {
        String out = template == null ? "" : template;
        for (int i = 0; i < values.length; i += 2) out = out.replace("<" + values[i] + ">", escape(String.valueOf(values[i + 1])));
        return out;
    }

    /** 이름의 밑줄 등이 Discord 서식으로 바뀌지 않게 함. 시각 표시(<t:...>)는 그대로 둠 */
    static String escape(String value) { return value.startsWith("<t:") ? value : value.replaceAll("([\\\\*_~`|>])", "\\\\$1"); }

    private String line(String key, Object... values) { return text(config().getString("family.board.texts." + key, ""), values); }

    /** 게임을 멈춘 동안에는 시간이 흐르지 않으므로 남은 시간을 글로 적음 */
    private String until(long left) {
        return darkforest.gameService() != null && darkforest.gameService().paused() ? GameService.format(left) : "<t:" + (System.currentTimeMillis() + left + 30_000) / 60_000 * 60 + ":R>";
    }

    String render(FamilyData family) {
        List<String> blocks = new ArrayList<>();
        for (String section : config().getStringList("family.board.sections")) {
            List<String> lines = switch (section) {
                case "game" -> game();
                case "members" -> members(family);
                case "pylons" -> pylons(family);
                case "storage" -> gifts(family);
                case "cooldowns" -> cooldowns(family);
                case "votes" -> votes(family);
                default -> List.of();
            };
            lines = lines.stream().filter(line -> !line.isBlank()).toList();
            if (!lines.isEmpty()) blocks.add(String.join("\n", lines));
        }
        return blocks.isEmpty() ? line("empty") : String.join("\n\n", blocks);
    }

    private List<String> game() {
        GameService game = darkforest.gameService();
        return game == null ? List.of() : List.of(line(game.paused() ? "game-paused" : game.running() ? "game-running" : "game-waiting"));
    }

    private List<String> members(FamilyData family) {
        List<String> out = new ArrayList<>(List.of(line("members", "online", families.online(family).size(), "members", family.participantCount())));
        for (String name : family.participants()) {
            Identity identity = families.identity(name);
            GameService game = darkforest.gameService();
            String role = line(family.isLeader(name) ? "role-leader" : "role-member");
            if (identity != null && game != null && game.waitingForPylon(identity.uniqueId())) out.add(line("member-waiting", "player", name, "role", role));
            else if (identity != null && game != null && game.remaining(identity.uniqueId()) > 0) out.add(line("member-dead", "player", name, "role", role, "time", until(game.remaining(identity.uniqueId()))));
            else out.add(line(identity != null && Bukkit.getPlayer(identity.uniqueId()) != null ? "member-online" : "member-offline", "player", name, "role", role));
        }
        return out;
    }

    private List<String> pylons(FamilyData family) {
        PylonService pylons = darkforest.pylonService();
        if (pylons == null) return List.of();
        List<PylonData> own = pylons.of(family.familyName());
        int off = (int) own.stream().filter(pylon -> !pylon.active()).count();
        List<String> out = new ArrayList<>(List.of(line(own.isEmpty() ? "pylons-none" : "pylons", "pylons", own.size(), "active", own.size() - off, "inactive", off)));
        if (off > 0) out.add(line("pylons-inactive", "inactive", off));
        int decoys = pylons.decoys().of(family.familyName()).size();
        if (decoys > 0) out.add(line("decoys", "decoys", decoys));
        if (pylons.lost(family.familyName()) > 0) out.add(line("pylons-lost", "lost", pylons.lost(family.familyName())));
        LastStand stand = pylons.lastStand();
        if (stand.active(family.familyName())) out.add(line("last-stand", "time", until(stand.left(family.familyName()))));
        return out;
    }

    private List<String> gifts(FamilyData family) {
        PylonService pylons = darkforest.pylonService();
        if (pylons == null) return List.of();
        List<String> items = new ArrayList<>();
        for (String id : pylons.gifts().ids()) {
            int amount = pylons.gifts().amount(family.familyName(), id);
            var sample = amount > 0 ? darkforest.items().create(id, 1) : null;
            if (amount > 0) items.add((sample == null ? id : io.github.lumpq.darkforest.core.text.Mini.plain(io.github.lumpq.darkforest.core.util.TextUtil.effectiveName(sample))) + " " + amount);
        }
        return items.isEmpty() ? List.of() : List.of(line("gifts", "items", String.join(", ", items)));
    }

    private List<String> cooldowns(FamilyData family) {
        PylonService pylons = darkforest.pylonService();
        if (pylons == null) return List.of();
        List<String> out = new ArrayList<>();
        long scout = pylons.scoutLeft(family.familyName());
        if (scout > 0) out.add(line("scout", "time", until(scout)));
        if (pylons.lastStand().unlocked(family.familyName()) && !pylons.lastStand().active(family.familyName())) {
            long left = pylons.lastStand().cooldown(family.familyName());
            out.add(left > 0 ? line("last-stand-cooldown", "time", until(left)) : line("last-stand-ready"));
        }
        return out;
    }

    private List<String> votes(FamilyData family) {
        List<String> out = new ArrayList<>();
        if (darkforest.votes() != null) for (Vote vote : darkforest.votes().of(family.familyName())) {
            out.add(line("vote", "question", darkforest.votes().title(vote), "turnout", darkforest.votes().turnout(vote), "time", "<t:" + vote.endsAt() / 1000 + ":R>"));
        }
        return out;
    }
}
