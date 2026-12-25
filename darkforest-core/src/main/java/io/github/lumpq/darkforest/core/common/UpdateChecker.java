package io.github.lumpq.darkforest.core.common;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 서버를 켤 때 GitHub 릴리스에 지금보다 높은 정식 버전이 있으면 콘솔과 관리자에게 알립니다. 1.1.0-beta.1 같은 시험판은
 * 알리지 않습니다. 서버 정보는 보내지 않습니다.
 */
public final class UpdateChecker implements Listener {
    public static final URI RELEASES = URI.create("https://api.github.com/repos/snow1026/Darkforest/releases?per_page=100");
    private static final String PAGE = "https://github.com/snow1026/Darkforest/";
    private static final Pattern VERSION = Pattern.compile("v?(\\d{1,6})(?:\\.(\\d{1,6}))?(?:\\.(\\d{1,6}))?([-+].+)?");

    /** @param url 내려받을 페이지 */
    public record Release(String version, String url) {}

    private final Plugin plugin;
    private final URI source;
    private final String current;
    private volatile Release available;

    public UpdateChecker(Plugin plugin, URI source, String current) {
        this.plugin = plugin;
        this.source = source;
        this.current = current;
    }

    /** 시작할 때 한 번 호출. 서버가 켜지는 것을 늦추지 않도록 다른 스레드에서 확인 */
    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Scheduler.runAsync(plugin, this::check);
    }

    private void check() {
        try {
            Release latest = newest(fetch(), current);
            if (latest == null) return;
            available = latest;
            plugin.getLogger().warning("새 버전 " + latest.version() + "이(가) 나왔습니다. 현재 " + current + "을(를) 사용 중입니다: " + latest.url());
            Scheduler.runGlobal(plugin, () -> {
                for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntity(plugin, player, () -> tell(player));
            });
        } catch (IOException | RuntimeException e) { // 인터넷이 막힌 서버에서도 문제없이 동작해야 함
            plugin.getLogger().fine("새 버전을 확인하지 못했습니다: " + e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String fetch() throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            HttpRequest request = HttpRequest.newBuilder(source).timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json").header("User-Agent", "Darkforest-UpdateChecker").build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
            return response.body();
        }
    }

    /** GitHub의 릴리스 목록에서 현재보다 높은 정식 버전 가운데 가장 높은 것. 없으면 null */
    static Release newest(String json, String current) {
        Release best = null;
        for (JsonElement element : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject release = element.getAsJsonObject();
            if (release.get("draft").getAsBoolean() || release.get("prerelease").getAsBoolean()) continue;
            String version = release.get("tag_name").getAsString().replaceFirst("^v", "");
            String url = release.get("html_url").getAsString();
            if (url.startsWith(PAGE) && isNewer(version, best == null ? current : best.version())) best = new Release(version, url);
        }
        return best;
    }

    /** latest가 시험판이면 언제나 false. 현재가 1.1.0-beta.1 같은 시험판이면 같은 번호의 정식 버전이 더 높음 */
    static boolean isNewer(String latest, String current) {
        Matcher a = VERSION.matcher(latest);
        Matcher b = VERSION.matcher(current);
        if (!a.matches() || !b.matches() || a.group(4) != null) return false;
        for (int i = 1; i <= 3; i++) {
            int result = Integer.compare(number(a.group(i)), number(b.group(i)));
            if (result != 0) return result > 0;
        }
        return b.group(4) != null && b.group(4).startsWith("-");
    }

    private static int number(String text) { return text == null ? 0 : Integer.parseInt(text); }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (available != null) Scheduler.runEntityLater(plugin, event.getPlayer(), () -> tell(event.getPlayer()), 40L); // 접속 메시지에 묻히지 않게 조금 뒤에 보냄
    }

    private void tell(Player player) {
        Release release = available;
        if (release == null || !player.hasPermission(io.github.lumpq.darkforest.core.admin.Access.SETTINGS)) return;
        TextUtil.send(player, "<yellow>[Darkforest] 새 버전 <white>" + Mini.escape(release.version()) + "</white>이(가) 나왔습니다. <gray>(현재 " + Mini.escape(current) + ")");
        TextUtil.send(player, "<aqua><click:open_url:'" + release.url() + "'>" + Mini.escape(release.url()) + "</click>");
    }
}
