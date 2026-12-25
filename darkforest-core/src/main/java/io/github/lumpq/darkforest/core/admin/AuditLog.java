package io.github.lumpq.darkforest.core.admin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 누가 어떤 관리 작업을 했는지 logs/admin-년-월.jsonl 에 남깁니다. 지운 가문이나 바꾼 설정을 나중에 확인할 때 사용합니다. */
public final class AuditLog implements Listener {
    public enum Type { COMMAND, SCREEN, DISCORD, STORAGE, SUSPICION }

    /** @param who 플레이어 이름, "콘솔" 또는 "Discord: 이름" */
    public record Entry(long time, Type type, String who, String text) {
        public String clock() { return CLOCK.format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())); }
    }

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss");
    private static final int RECENT = 1000;
    private static final Pattern FILE = Pattern.compile("admin-(\\d{4}-\\d{2})\\.jsonl");
    /** 보기만 하는 하위 명령어 */
    private static final Set<String> READ_ONLY = Set.of("", "status", "result", "결과", "redeem", "재획득", "admin", "관리자", "log", "기록", "inspect", "조사");
    private static final Set<String> READ_ONLY_ACTIONS = Set.of("list", "목록", "info", "정보", "status", "show", "보기");

    private final DarkforestImpl darkforest;
    private final Path folder;
    private final Gson gson = new GsonBuilder().disableHtmlEscaping().create();
    private final Deque<Entry> recent = new ArrayDeque<>();

    public AuditLog(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.folder = darkforest.plugin().getDataFolder().toPath().resolve("logs");
        read();
        prune();
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }

    // ------------------------------------------------------------ 파일
    private List<Path> files() {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(path -> FILE.matcher(path.getFileName().toString()).matches()).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private void read() {
        for (Path path : files().reversed()) {
            if (recent.size() >= RECENT) return;
            try {
                List<Entry> entries = new ArrayList<>();
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    try {
                        Entry entry = gson.fromJson(line, Entry.class);
                        if (entry != null && entry.type() != null && entry.who() != null && entry.text() != null) entries.add(entry);
                    } catch (RuntimeException ignored) { } // 쓰다가 서버가 꺼진 줄
                }
                for (Entry entry : entries.reversed()) if (recent.size() < RECENT) recent.addLast(entry);
            } catch (IOException e) {
                darkforest.plugin().getLogger().warning("관리자 기록을 읽지 못했습니다 (" + path.getFileName() + "): " + e.getMessage());
            }
        }
    }

    /** 보관 기간이 지난 달의 파일을 지움. 0이면 지우지 않음 */
    private void prune() {
        int days = config().getInt("admin.log.keep-days", 180);
        if (days <= 0) return;
        YearMonth oldest = YearMonth.from(LocalDate.now().minusDays(days));
        for (Path path : files()) {
            var name = FILE.matcher(path.getFileName().toString());
            if (!name.matches() || !YearMonth.parse(name.group(1)).isBefore(oldest)) continue;
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) { }
        }
    }

    public synchronized void add(Type type, String who, String text) {
        if (!config().getBoolean("admin.log.enabled", true)) return;
        String line = text.replaceAll("\\s+", " ").strip();
        Entry entry = new Entry(System.currentTimeMillis(), type, who, line.length() > 500 ? line.substring(0, 500) + "…" : line);
        recent.addFirst(entry);
        if (recent.size() > RECENT) recent.removeLast();
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve("admin-" + YearMonth.now() + ".jsonl"), gson.toJson(entry) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            darkforest.plugin().getLogger().warning("관리자 기록을 저장하지 못했습니다: " + e.getMessage());
        }
        if (type != Type.SUSPICION && darkforest.alerts() != null) darkforest.alerts().send("log", "📋 **" + who + "** " + entry.text());
    }

    public void add(Type type, CommandSender who, String text) { add(type, name(who), text); }

    static String name(CommandSender sender) { return sender instanceof Player ? sender.getName() : "콘솔"; }

    /**
     * 최근 순서. 메모리에 있는 {@value RECENT}건에서 찾음
     *
     * @param filter 이름이나 내용에 들어 있는 글자. 비어 있으면 전체
     */
    public synchronized List<Entry> recent(String filter) {
        String text = filter.toLowerCase(Locale.ROOT);
        return recent.stream().filter(entry -> text.isEmpty() || entry.who().toLowerCase(Locale.ROOT).contains(text) || entry.text().toLowerCase(Locale.ROOT).contains(text)).toList();
    }

    // ------------------------------------------------------------ 명령어
    /** 기록할 명령어면 앞의 /를 뗀 내용, 아니면 null. extra 는 함께 기록할 다른 명령어 */
    static String recorded(String command, List<String> extra) {
        String line = command.startsWith("/") ? command.substring(1).strip() : command.strip();
        String[] words = line.split("\\s+");
        String label = words[0].toLowerCase(Locale.ROOT);
        label = label.substring(label.indexOf(':') + 1);
        if (!label.equals("darkforest") && !label.equals("df")) return extra.contains(label) ? line : null;
        String sub = words.length > 1 ? words[1].toLowerCase(Locale.ROOT) : "";
        String action = words.length > 2 ? words[2].toLowerCase(Locale.ROOT) : "";
        if (READ_ONLY.contains(sub) || READ_ONLY_ACTIONS.contains(action)) return null;
        if ((sub.equals("rules") || sub.equals("규칙") || sub.equals("pack")) && action.isEmpty()) return null;
        return line;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String line = recorded(event.getMessage(), config().getStringList("admin.log.commands"));
        if (line == null) return;
        boolean own = line.matches("(?i)([a-z0-9_-]+:)?(darkforest|df)(\\s.*)?");
        if (own ? player.hasPermission(Access.GAME) || player.hasPermission(Access.SETTINGS) || player.hasPermission("darkforest.end.admin") : player.isOp() || player.hasPermission(Access.VIEW)) add(Type.COMMAND, player, "/" + line);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsole(ServerCommandEvent event) {
        if (!(event.getSender() instanceof ConsoleCommandSender || event.getSender() instanceof RemoteConsoleCommandSender)) return; // 명령 블록 제외
        String line = recorded(event.getCommand(), config().getStringList("admin.log.commands"));
        if (line != null) add(Type.COMMAND, event.getSender(), "/" + line);
    }
}
