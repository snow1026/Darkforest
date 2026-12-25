package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 짧은 시간에 귀한 광물만 지나치게 많이 캔 사람을 관리자에게 알립니다. 투시 프로그램을 쓰면 돌은 거의 캐지 않고 광물만 찾아가므로
 * 캔 블록 가운데 광물의 비율을 함께 봅니다. 의심일 뿐이므로 처벌하지 않습니다.
 */
public final class MiningWatch implements Listener {
    /** 한 사람이 최근에 캔 블록. ore는 광물 규칙의 이름, 다른 블록이면 빈 문자열 */
    record Dig(long time, String ore) {}

    /** @param percent 캔 블록 가운데 그 광물의 비율 */
    record Finding(String ore, int amount, int total, double percent) {}

    private final DarkforestImpl darkforest;
    private final Map<UUID, Deque<Dig>> digs = new ConcurrentHashMap<>();
    private final Map<String, Long> told = new ConcurrentHashMap<>();
    /** 플레이어가 놓은 광물. 다시 캐는 것을 세지 않음 */
    private final Set<String> placed = Collections.synchronizedSet(Collections.newSetFromMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) { return size() > 20_000; }
    }));

    public MiningWatch(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }
    private boolean enabled() { return config().getBoolean("admin.suspicion.mining.enabled", true); }
    private static String at(Block block) { return block.getWorld().getName() + ' ' + block.getX() + ' ' + block.getY() + ' ' + block.getZ(); }

    /** 이 블록에 해당하는 규칙의 이름. 없으면 빈 문자열 */
    private String ore(Block block) {
        ConfigurationSection rules = config().getConfigurationSection("admin.suspicion.mining.rules");
        if (rules != null) for (String name : rules.getKeys(false)) if (rules.getStringList(name + ".blocks").contains(block.getType().name())) return name;
        return "";
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (enabled() && !ore(event.getBlockPlaced()).isEmpty()) placed.add(at(event.getBlockPlaced()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (!enabled() || player.getGameMode() != GameMode.SURVIVAL || !block.getType().isSolid()) return;
        String ore = ore(block);
        if (!ore.isEmpty() && placed.remove(at(block))) return;
        long now = System.currentTimeMillis();
        long window = Durations.parse(config().getString("admin.suspicion.mining.window", "15m"), Duration.ofMinutes(15)).toMillis();
        Finding finding;
        Deque<Dig> recent = digs.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
        synchronized (recent) {
            recent.addLast(new Dig(now, ore));
            while (!recent.isEmpty() && (recent.peekFirst().time() < now - window || recent.size() > 20_000)) recent.removeFirst();
            if (ore.isEmpty()) return;
            String rule = "admin.suspicion.mining.rules." + ore;
            finding = judge(recent, ore, config().getInt("admin.suspicion.mining.minimum-blocks", 120), config().getInt(rule + ".amount", 40), config().getDouble(rule + ".percent", 8));
        }
        if (darkforest.records() != null) darkforest.records().mined(player.getUniqueId(), ore);
        if (finding != null) report(player, finding, window, now);
    }

    /** @return 의심할 만하지 않으면 null */
    static Finding judge(Iterable<Dig> digs, String ore, int minimum, int amount, double percent) {
        int total = 0;
        int found = 0;
        for (Dig dig : digs) {
            total++;
            if (dig.ore().equals(ore)) found++;
        }
        double ratio = total == 0 ? 0 : found * 100d / total;
        return total >= minimum && found >= amount && ratio >= percent ? new Finding(ore, found, total, ratio) : null;
    }

    private void report(Player player, Finding finding, long window, long now) {
        long rest = Durations.parse(config().getString("admin.suspicion.cooldown", "30m"), Duration.ofMinutes(30)).toMillis();
        String key = player.getUniqueId() + ":" + finding.ore();
        if (told.getOrDefault(key, 0L) > now) return;
        told.put(key, now + rest);
        String name = config().getString("admin.suspicion.mining.rules." + finding.ore() + ".name", finding.ore());
        String text = Durations.format(Duration.ofMillis(window)) + " 동안 캔 블록 " + finding.total() + "개 중 " + name + " " + finding.amount() + "개 (" + Math.round(finding.percent() * 10) / 10d + "%), 위치 "
                + player.getWorld().getName() + " " + player.getLocation().getBlockX() + ", " + player.getLocation().getBlockY() + ", " + player.getLocation().getBlockZ();
        if (darkforest.records() != null) darkforest.records().suspected(player.getUniqueId());
        darkforest.audit().add(AuditLog.Type.SUSPICION, player.getName(), text);
        darkforest.alerts().send("suspicion", "🔎 **부정행위 의심** " + player.getName() + ": " + text);
        String mini = "<red>[의심] <white><click:run_command:'/darkforest inspect " + player.getName() + "'><hover:show_text:'<gray>클릭하면 자세히 봅니다'>" + player.getName() + "</hover></click> <gray>" + Mini.escape(text);
        for (Player admin : Bukkit.getOnlinePlayers()) if (admin.hasPermission(Access.VIEW) && !admin.equals(player)) Scheduler.runEntity(darkforest.plugin(), admin, () -> TextUtil.send(admin, mini));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // 나갔다 들어와 기록을 지우지 못하게 시간이 지난 것만 정리
        long old = System.currentTimeMillis() - Duration.ofHours(1).toMillis();
        digs.values().removeIf(recent -> {
            synchronized (recent) {
                return recent.isEmpty() || recent.peekLast().time() < old;
            }
        });
        told.values().removeIf(until -> until < System.currentTimeMillis());
    }

    /** 최근에 캔 블록 수. 광물 이름 → 개수, 전체는 "" */
    Map<String, Integer> recent(UUID id) {
        Map<String, Integer> out = new HashMap<>();
        Deque<Dig> recent = digs.get(id);
        if (recent != null) synchronized (recent) {
            for (Dig dig : recent) {
                out.merge("", 1, Integer::sum);
                if (!dig.ore().isEmpty()) out.merge(dig.ore(), 1, Integer::sum);
            }
        }
        return out;
    }
}
