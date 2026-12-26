package io.github.lumpq.darkforest.core.hud;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBadges.Badge;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 리소스팩을 적용한 사람에게 보이는 화면 표시: 한 줄 체력, 전투 상태, 버프와 디버프.
 *
 * <p>액션바의 글자 이미지를 체력 자리까지 내려 그립니다. 액션바는 하나뿐이라 플러그인의 다른 액션바 안내도 여기에 함께 그립니다.
 */
public final class Hud implements Listener {
    /** 액션바 안내가 보이는 시간 */
    private static final long MESSAGE = 3000;
    /** 화면 가운데에서 잰 체력 막대의 왼쪽 끝과, 테두리를 뺀 길이 */
    private static final int BAR_X = -91, BAR = 79;
    private static final int ICON = 11;

    private record Message(String text, long until) {}
    /** @param icon 그림 이름 @param number 오른쪽 아래에 적을 수. 없으면 0 */
    private record Status(String icon, int number) {}

    private static final class View {
        String sent = "";
        long at;
        boolean scaled;
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private final Map<UUID, Message> messages = new ConcurrentHashMap<>();
    private long ticks;

    public Hud(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    private ConfigurationSection config() { return plugin.getConfig().getConfigurationSection("hud"); }
    private boolean on(Player player) { return config() != null && config().getBoolean("enabled", true) && darkforest.textures().visibleTo(player); }

    /** @return HUD에 함께 그리면 true. 보이지 않는 사람이면 원래 액션바로 보내야 함 */
    public boolean message(Player player, String mini) {
        if (!on(player) || !views.containsKey(player.getUniqueId())) return false;
        messages.put(player.getUniqueId(), new Message(mini, System.currentTimeMillis() + MESSAGE));
        return true;
    }

    /** 2틱마다 호출 */
    public void tick() {
        ConfigurationSection s = config();
        if (s == null || ++ticks % Math.max(1, s.getInt("update-ticks", 4) / 2) != 0) return;
        for (Player player : Bukkit.getOnlinePlayers()) Scheduler.runEntity(plugin, player, () -> draw(player));
    }

    private void draw(Player player) {
        View view = views.get(player.getUniqueId());
        if (!on(player)) {
            if (view != null) release(player);
            return;
        }
        if (view == null) views.put(player.getUniqueId(), view = new View());
        ConfigurationSection s = config();
        boolean alive = player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE;
        boolean health = darkforest.textures().hearts();
        if (health != view.scaled) { // 하트가 여러 줄이면 방어구 표시가 위로 밀리므로 클라이언트에는 늘 한 줄로 보냄
            view.scaled = health;
            player.setHealthScale(20);
            player.setHealthScaled(health);
        }
        Line line = new Line();
        if (alive && health) health(player, line, s.getConfigurationSection("health"));
        if (s.getBoolean("status.enabled", true)) status(player, line, s.getConfigurationSection("status"));
        String hud = line.done();
        Message message = messages.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (message != null && message.until() < now) {
            messages.remove(player.getUniqueId());
            message = null;
        }
        // 안내 글의 폭만큼 시작점이 왼쪽으로 밀리므로 HUD를 절반만큼 되돌려 그림
        int half = message == null ? 0 : width(Mini.plain(message.text())) / 2;
        String out = hud.isEmpty() ? "" : Textures.shift(half) + hud + Textures.shift(-half);
        if (message != null) out += message.text();
        if (out.isEmpty() && view.sent.isEmpty() || out.equals(view.sent) && now - view.at < 1000) return; // 액션바는 3초 뒤 사라지므로 바뀌지 않아도 1초마다 다시 보냄
        view.sent = out;
        view.at = now;
        SnowText.of(out.isEmpty() ? " " : out).actionBar(player);
    }

    // ------------------------------------------------------------ 체력
    private static String color(ConfigurationSection s, String name, String fallback) {
        String color = s.getString("colors." + name, fallback);
        return color.matches("#[0-9a-fA-F]{6}") ? color : fallback;
    }

    private void health(Player player, Line line, ConfigurationSection s) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? 20 : Math.max(1, attribute.getValue()), now = Math.clamp(player.getHealth(), 0, max);
        String color = player.hasPotionEffect(PotionEffectType.WITHER) ? color(s, "wither", "#6b5560") : player.hasPotionEffect(PotionEffectType.POISON) ? color(s, "poison", "#86b82e")
                : player.getFreezeTicks() >= player.getMaxFreezeTicks() ? color(s, "frozen", "#6cc4ff") : now / max * 100 <= s.getDouble("low", 30) ? color(s, "low", "#ff6a3c") : color(s, "normal", "#e0323c");
        line.put(BAR_X, "hud_bar", BAR + 2, null);
        fill(line, "hud_fill_", now <= 0 ? 0 : Math.max(1, (int) Math.round(BAR * now / max)), color);
        fill(line, "hud_line_", (int) Math.min(BAR, Math.ceil(BAR * player.getAbsorptionAmount() / max)), color(s, "absorption", "#ffd34d"));
        boolean hearts = !s.getString("unit", "hearts").equalsIgnoreCase("points");
        String text = amount(now, hearts) + "h_/_" + amount(max, hearts) + "h";
        int width = -1;
        for (char letter : text.toCharArray()) width += letter(letter) + 1;
        int x = BAR_X + 1 + (BAR - width) / 2;
        for (char letter : text.toCharArray()) {
            if (letter != '_') line.put(x, "hud_num_" + switch (letter) { case 'h' -> "heart"; case '/' -> "slash"; case '.' -> "dot"; default -> String.valueOf(letter); }, letter(letter), null);
            x += letter(letter) + 1;
        }
    }

    /** 하트 한 칸은 체력 2. 반 칸은 .5 로 적음 */
    static String amount(double health, boolean hearts) {
        int points = (int) Math.ceil(health - 1e-6);
        return !hearts ? String.valueOf(points) : points / 2 + (points % 2 == 0 ? "" : ".5");
    }

    private static int letter(char letter) { return switch (letter) { case 'h' -> 7; case '_', '.' -> 1; case '/' -> 4; default -> 5; }; }

    /** 폭이 2의 거듭제곱인 조각을 이어 붙여 1픽셀 단위로 채움 */
    private static void fill(Line line, String piece, int pixels, String color) {
        int x = BAR_X + 1;
        for (int size = 64; size > 0; size /= 2) if ((pixels & size) != 0) {
            line.put(x, piece + size, size, color);
            x += size;
        }
    }

    // ------------------------------------------------------------ 상태
    private void status(Player player, Line line, ConfigurationSection s) {
        List<Status> shown = new ArrayList<>();
        long now = System.currentTimeMillis();
        long left = darkforest.runeCombat() == null ? 0 : darkforest.runeCombat().fighting(player);
        if (left > 0 && s.getBoolean("combat", true)) shown.add(new Status("combat", seconds(left)));
        List<String> hidden = s.getStringList("hidden");
        if (darkforest.runeCombat() != null) for (Badge badge : darkforest.runeCombat().badges().of(player.getUniqueId())) {
            if (!hidden.contains(badge.id())) shown.add(new Status(badge.id(), badge.count() > 0 ? badge.count() : seconds(badge.until() - now)));
        }
        if (s.getBoolean("potions", true)) player.getActivePotionEffects().stream().filter(effect -> !hidden.contains(effect.getType().getKey().getKey()) && Textures.POTIONS.contains(effect.getType().getKey().getKey()))
                .sorted(Comparator.comparing((PotionEffect effect) -> effect.getType().getCategory() != PotionEffectTypeCategory.HARMFUL).thenComparing(effect -> effect.getType().getKey().getKey()))
                .forEach(effect -> shown.add(new Status("potion_" + effect.getType().getKey().getKey(), effect.getDuration() < 0 || effect.isAmbient() ? 0 : seconds(effect.getDuration() * 50L))));
        // 체력 막대의 왼쪽으로 하나씩 놓음
        int x = BAR_X - 4 - ICON;
        for (Status status : shown.subList(0, Math.min(shown.size(), Math.clamp(s.getInt("max", 8), 1, 20)))) {
            line.put(x, "hud_status_" + status.icon(), ICON, null);
            if (status.number() > 0 && status.number() < 100) {
                String number = String.valueOf(status.number());
                for (int i = 0; i < number.length(); i++) line.put(x + ICON - 3 - 4 * (number.length() - 1 - i), "hud_tiny_" + number.charAt(i), 3, null);
            }
            x -= ICON + 2;
        }
    }

    private static int seconds(long millis) { return (int) Math.ceil(millis / 1000.0); }

    // ------------------------------------------------------------ 그리기
    /** 화면 가운데를 0으로 하여 글자 이미지를 원하는 자리에 놓고, 끝나면 가운데로 돌아옴 */
    private static final class Line {
        private final StringBuilder out = new StringBuilder();
        private int x;

        void put(int to, String name, int width, String color) {
            String glyph = Textures.raw("hud/" + name);
            if (glyph.isEmpty()) return; // 아직 팩에 없음
            out.append(Textures.shift(to - x)).append('<').append(color == null ? "white" : color).append('>').append(glyph).append("</").append(color == null ? "white" : color).append('>');
            x = to + width + 1; // 글자 이미지는 폭보다 1픽셀 더 나아감
        }

        String done() {
            out.append(Textures.shift(-x));
            x = 0;
            return out.toString();
        }
    }

    /** 바닐라 글꼴로 적었을 때의 폭 */
    static int width(String text) {
        int width = 0;
        for (int at = 0; at < text.length(); at++) {
            char letter = text.charAt(at);
            width += letter == ' ' || "It[]".indexOf(letter) >= 0 ? 4 : "i!,.:;|'".indexOf(letter) >= 0 ? 2 : letter == 'l' || letter == '`' ? 3 : "fk<>(){}\"*".indexOf(letter) >= 0 ? 5 : letter == '@' || letter == '~' ? 7
                    : letter < 128 ? 6 : letter >= 0xAC00 && letter <= 0xD7A3 ? 8 : 9;
        }
        return width;
    }

    // ------------------------------------------------------------ 정리
    private void release(Player player) {
        View view = views.remove(player.getUniqueId());
        messages.remove(player.getUniqueId());
        if (view != null && view.scaled) player.setHealthScaled(false);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { release(event.getPlayer()); }

    public void shutdown() { for (Player player : Bukkit.getOnlinePlayers()) try { release(player); } catch (RuntimeException ignored) { } } // Folia에서는 다른 스레드의 플레이어를 고칠 수 없음
}
