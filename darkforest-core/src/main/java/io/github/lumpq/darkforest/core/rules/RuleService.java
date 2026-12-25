package io.github.lumpq.darkforest.core.rules;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.DiscordRules;
import io.github.lumpq.darkforest.core.auth.DiscordRules.Card;
import io.github.lumpq.darkforest.core.config.Configs;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.JsonFile;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 설정으로 만든 규칙을 게임과 Discord에 보냅니다. Discord에는 규칙 글 하나를 계속 고쳐 쓰고, 설정이 바뀌면 달라진 내용을 새 글로
 * 올립니다. 마지막으로 올린 규칙은 rules/state.json에 있어 서버를 꺼 둔 동안 고친 것도 다시 켤 때 알립니다.
 */
public final class RuleService {
    public record Result(boolean ok, String message) {}

    /** 규칙 문장의 형식. 문장을 고쳐 쓰면 올려서, 설정이 그대로인데 패치로 알리는 일을 막음 */
    private static final int BOOK = 1;
    private static final int MAX_DETAILS = 40;

    private static final class State {
        int book;
        String channelId = "";
        List<String> messageIds = new ArrayList<>();
        Map<String, String> rules = new LinkedHashMap<>();
        Map<String, String> details = new LinkedHashMap<>();
        Map<String, String> titles = new LinkedHashMap<>();

        State normalized() {
            if (channelId == null) channelId = "";
            if (messageIds == null) messageIds = new ArrayList<>();
            if (rules == null) rules = new LinkedHashMap<>();
            if (details == null) details = new LinkedHashMap<>();
            if (titles == null) titles = new LinkedHashMap<>();
            return this;
        }
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final JsonFile<State> file;
    private final State state;
    private final Map<String, YamlConfiguration> lastGood = new ConcurrentHashMap<>();
    private volatile long dueAt;
    private boolean busy;

    public RuleService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("rules/state.json"), State.class, State::new, plugin.getLogger());
        this.state = file.load().normalized();
    }

    private FileConfiguration config() { return plugin.getConfig(); }

    // ------------------------------------------------------------ 규칙 만들기
    /** 강화나 아이템 설정처럼 따로 읽는 파일. 문법이 잘못되었으면 마지막으로 읽은 내용 */
    private YamlConfiguration read(String name) {
        YamlConfiguration own = new YamlConfiguration();
        Path path = plugin.getDataFolder().toPath().resolve(name);
        try (InputStream input = plugin.getResource(name)) {
            if (Files.exists(path)) own.loadFromString(Files.readString(path, StandardCharsets.UTF_8));
            YamlConfiguration merged = new YamlConfiguration();
            if (input != null) own.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(input, StandardCharsets.UTF_8)));
            java.util.Set<String> roots = new java.util.LinkedHashSet<>(own.getKeys(false));
            if (own.getDefaults() != null) roots.addAll(own.getDefaults().getKeys(false));
            for (String root : roots) Configs.copy(own, merged, root);
            lastGood.put(name, merged);
            return merged;
        } catch (IOException | InvalidConfigurationException e) {
            return lastGood.get(name);
        }
    }

    private List<RuleBook.Section> build() {
        return new RuleBook(config(), or(read("enhance.yml")), or(read("enchant.yml")), or(read("items.yml"))).build();
    }

    private static YamlConfiguration or(YamlConfiguration yaml) { return yaml == null ? new YamlConfiguration() : yaml; }

    /** @return 읽을 수 없는 파일이 있으면 null */
    private Map<String, String> details() {
        Map<String, String> out = new LinkedHashMap<>();
        YamlConfiguration enhance = read("enhance.yml");
        YamlConfiguration abilities = read("abilities.yml");
        YamlConfiguration enchant = read("enchant.yml");
        YamlConfiguration items = read("items.yml");
        if (enhance == null || abilities == null || enchant == null || items == null) return null;
        RuleChanges.details(out, "강화", enhance, "restrictions");
        RuleChanges.details(out, "강화 능력", abilities, "attributes", "skills");
        RuleChanges.details(out, "랜덤 인챈트", enchant, "restrictions", "items", "count", "enchants", "curses", "roll", "lock", "unlock");
        RuleChanges.details(out, "아이템", items, "groups", "costs");
        RuleChanges.details(out, "엔더 드래곤", config(), "dragon.skills", "dragon.rewards");
        if (config().getBoolean("pylon.features.upgrade")) RuleChanges.details(out, "파일런 강화", config(), config().getString("pylon.upgrade.mode", "tree").equals("level") ? "pylon.upgrade.levels" : "pylon.upgrade.tree");
        return out;
    }

    // ------------------------------------------------------------ 게임
    List<String> names() {
        List<String> out = new ArrayList<>(List.of("all"));
        build().forEach(section -> out.add(section.id()));
        return out;
    }

    /** 항목 목록. 누르면 내용이 나옴 */
    public void index(CommandSender to) {
        List<RuleBook.Section> sections = build();
        TextUtil.send(to, "<yellow>" + title() + " <gray>(항목을 누르면 자세히 봅니다)");
        for (int i = 0; i < sections.size(); i++) {
            String command = "/darkforest rules show " + (i + 1);
            TextUtil.send(to, "<click:run_command:'" + command + "'><hover:show_text:'<gray>" + command + "'><gray>" + (i + 1) + ". <white>" + Mini.escape(sections.get(i).title()) + "</hover></click>");
        }
    }

    boolean show(CommandSender to, String name) {
        List<RuleBook.Section> sections = build();
        if (name.equalsIgnoreCase("all")) {
            sections.forEach(section -> section(to, section));
            return true;
        }
        for (int i = 0; i < sections.size(); i++) {
            if (!name.equals(String.valueOf(i + 1)) && !name.equalsIgnoreCase(sections.get(i).id())) continue;
            section(to, sections.get(i));
            return true;
        }
        return false;
    }

    private static void section(CommandSender to, RuleBook.Section section) {
        TextUtil.send(to, "<yellow>■ " + Mini.escape(section.title()));
        for (RuleBook.Rule rule : section.rules()) TextUtil.send(to, "<dark_gray>- <white>" + Mini.escape(rule.text()));
    }

    /** 접속한 모두에게 보냄. 기본은 목록이고 rules.ingame.full 이면 전체 내용 */
    public void broadcast() {
        boolean full = config().getBoolean("rules.ingame.full", false);
        for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntity(plugin, player, () -> {
            if (full) show(player, "all");
            else index(player);
        });
    }

    private String title() { return config().getString("rules.title", "게임 규칙"); }

    // ------------------------------------------------------------ Discord
    private boolean automatic() { return config().getBoolean("rules.discord.enabled", true) && config().getBoolean("rules.discord.auto", true); }

    /** 설정을 다시 읽었을 때 호출. 여러 값을 이어서 고쳐도 한 번에 알리도록 마지막 변경 뒤에 기다림 */
    public void changed() { dueAt = System.currentTimeMillis() + Durations.parse(config().getString("rules.discord.delay", "30s"), Duration.ofSeconds(30)).toMillis(); }

    /** Discord에 연결되었을 때 호출. 처음이면 규칙을 올리고, 꺼 둔 동안 바뀐 설정이 있으면 알림 */
    public void botReady() { dueAt = System.currentTimeMillis() + 3000; }

    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        if (dueAt == 0 || System.currentTimeMillis() < dueAt) return;
        dueAt = 0;
        if (!automatic() || darkforest.auth() == null || !darkforest.auth().botConnected()) return; // 연결되면 다시 비교함
        send(false).thenAccept(result -> {
            if (result == null) return;
            if (result.ok()) plugin.getLogger().info(result.message());
            else plugin.getLogger().warning(result.message());
        });
    }

    /** 규칙 채널의 글을 지금 설정으로 고침. 바뀐 내용이 있으면 패치 내용도 올림 */
    public CompletableFuture<Result> publish() {
        if (!config().getBoolean("rules.discord.enabled", true)) return CompletableFuture.completedFuture(new Result(false, "규칙을 Discord로 보내지 않도록 설정되어 있습니다 (team.yml rules.discord.enabled)."));
        CompletableFuture<Result> result = new CompletableFuture<>();
        Scheduler.runGlobal(plugin, () -> send(true).whenComplete((sent, error) -> result.complete(error == null ? sent : new Result(false, "규칙을 만들지 못했습니다: " + error.getMessage()))));
        return result;
    }

    /** @return 자동으로 확인했을 때 보낼 것이 없으면 null */
    private synchronized CompletableFuture<Result> send(boolean manual) {
        if (darkforest.auth() == null) return CompletableFuture.completedFuture(new Result(false, "Discord 인증 모듈이 시작되지 않았습니다."));
        if (busy) {
            changed();
            return CompletableFuture.completedFuture(manual ? new Result(false, "규칙을 보내는 중입니다. 잠시 뒤 다시 시도하세요.") : null);
        }
        List<RuleBook.Section> sections = build();
        Map<String, String> details = details();
        Map<String, String> rules = RuleChanges.flat(sections);
        Map<String, String> titles = new LinkedHashMap<>(state.titles);
        sections.forEach(section -> titles.put(section.id(), section.title()));
        boolean first = state.messageIds.isEmpty();
        boolean reworded = state.book != BOOK;
        Map<String, List<String>> changes = first || reworded ? Map.of() : RuleChanges.of(state.rules, rules, titles);
        List<String> values = first || reworded || details == null || !config().getBoolean("rules.discord.other-values", true) ? List.of() : RuleChanges.details(state.details, details);
        if (!manual && !first && !reworded && changes.isEmpty() && values.isEmpty()) return CompletableFuture.completedFuture(null);
        boolean patch = config().getBoolean("rules.discord.patch-notes", true) && !(changes.isEmpty() && values.isEmpty());
        busy = true;
        CompletableFuture<Result> done = new CompletableFuture<>();
        darkforest.auth().publishRules(new DiscordRules.Post(config().getString("rules.discord.channel-id", "").trim(), config().getString("rules.discord.channel-name", "규칙").trim(), config().getBoolean("rules.discord.create-channel", true),
                state.channelId, List.copyOf(state.messageIds), cards(sections), patch ? patch(changes, values) : List.of())).whenComplete((posted, error) -> {
            synchronized (this) {
                busy = false;
                if (error != null) {
                    done.complete(new Result(false, "규칙을 Discord에 보내지 못했습니다: " + DiscordRules.reason(error)));
                    return;
                }
                state.channelId = posted.channelId();
                state.messageIds = new ArrayList<>(posted.messages());
                if (posted.patchError() == null) { // 패치 내용을 못 보냈으면 다음에 다시 비교해 보냄
                    state.book = BOOK;
                    state.rules = rules;
                    if (details != null) state.details = details;
                    state.titles = titles;
                }
                file.save(state);
            }
            done.complete(posted.patchError() != null ? new Result(false, "규칙은 고쳤지만 패치 내용을 보내지 못했습니다: " + posted.patchError())
                    : new Result(true, "Discord #" + posted.channelName() + " 채널에 규칙을 " + (first ? "올렸습니다." : patch ? "고치고 패치 내용을 올렸습니다." : "다시 적었습니다.")));
        });
        return done;
    }

    private List<Card> cards(List<RuleBook.Section> sections) {
        int color = color("rules.discord.color", 0x7fe0c8);
        List<Card> out = new ArrayList<>();
        String intro = config().getString("rules.discord.intro", "").strip();
        out.add(new Card("📜 " + title(), intro.isEmpty() ? "서버의 현재 설정에 따른 규칙입니다." : intro, color));
        for (int i = 0; i < sections.size(); i++) {
            out.add(new Card(i + 1 + ". " + sections.get(i).title(), String.join("\n", sections.get(i).rules().stream().map(rule -> "• " + rule.text()).toList()), color));
        }
        return out;
    }

    private List<Card> patch(Map<String, List<String>> changes, List<String> values) {
        int color = color("rules.discord.patch-color", 0xffd86b);
        StringBuilder text = new StringBuilder();
        changes.forEach((title, lines) -> text.append(text.isEmpty() ? "" : "\n\n").append("**").append(title).append("**\n").append(String.join("\n", lines)));
        if (!values.isEmpty()) {
            text.append(text.isEmpty() ? "" : "\n\n").append("**세부 수치**\n").append(String.join("\n", values.subList(0, Math.min(MAX_DETAILS, values.size()))));
            if (values.size() > MAX_DETAILS) text.append("\n외 ").append(values.size() - MAX_DETAILS).append("개");
        }
        return List.of(new Card("🛠️ 규칙 패치 (" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy년 M월 d일")) + ")", text.toString(), color));
    }

    private int color(String path, int fallback) {
        String value = config().getString(path, "").replace("#", "").trim();
        return value.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(value, 16) : fallback;
    }
}
