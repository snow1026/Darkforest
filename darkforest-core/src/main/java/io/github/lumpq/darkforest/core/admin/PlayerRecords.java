package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.JsonFile;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 관리자의 플레이어 조사에 쓰는 기록: 접속, 처치와 사망, 캔 광물. info/records.json 에 저장합니다. */
public final class PlayerRecords implements Listener {
    private static final int EVENTS = 30;

    /** @param kind kill 또는 death. @param other 상대. 플레이어가 아니면 원인 */
    public record Fight(long time, String kind, String other) {}

    public static final class Info {
        String name = "";
        long firstSeen;
        long lastJoin;
        long lastQuit;
        /** 끝난 접속을 모두 더한 시간(밀리초) */
        long played;
        /** 마지막으로 접속했을 때 관리자 권한이 있었는지. 점검 모드에서 접속을 허용할 때 사용 */
        boolean staff;
        int kills;
        int deaths;
        int gameKills;
        int gameDeaths;
        int suspicions;
        Map<String, Integer> mined = new HashMap<>();
        List<Fight> fights = new ArrayList<>();

        public String name() { return name; }
        public long firstSeen() { return firstSeen; }
        public long lastJoin() { return lastJoin; }
        public long lastQuit() { return lastQuit; }
        public int kills() { return kills; }
        public int deaths() { return deaths; }
        public int gameKills() { return gameKills; }
        public int gameDeaths() { return gameDeaths; }
        public int suspicions() { return suspicions; }
        public Map<String, Integer> mined() { return Map.copyOf(mined); }
        /** 최근 순서 */
        public List<Fight> fights() { return List.copyOf(fights).reversed(); }
        public long played(boolean online) { return played + (online && lastJoin > 0 ? System.currentTimeMillis() - lastJoin : 0); }
    }

    private static final class Data {
        Map<String, Info> players = new HashMap<>();
    }

    private final DarkforestImpl darkforest;
    private final JsonFile<Data> file;
    private final Map<UUID, Info> players = new ConcurrentHashMap<>();
    private boolean dirty;

    public PlayerRecords(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.file = new JsonFile<>(darkforest.plugin().getDataFolder().toPath().resolve("info/records.json"), Data.class, Data::new, darkforest.plugin().getLogger());
        Data data = file.load();
        if (data.players != null) data.players.forEach((id, player) -> {
            if (player == null) return;
            if (player.mined == null) player.mined = new HashMap<>();
            if (player.fights == null) player.fights = new ArrayList<>();
            players.put(UUID.fromString(id), player);
        });
    }

    public synchronized Info of(UUID id) { return players.get(id); }
    public synchronized boolean staff(UUID id) { return players.containsKey(id) && players.get(id).staff; }
    public synchronized List<Map.Entry<UUID, Info>> all() { return List.copyOf(players.entrySet()); }

    /** 접속한 적이 있는 사람의 UUID. 없으면 null */
    public synchronized UUID find(String name) {
        return players.entrySet().stream().filter(entry -> entry.getValue().name.equalsIgnoreCase(name)).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private Info get(UUID id) { return players.computeIfAbsent(id, ignored -> new Info()); }

    // ------------------------------------------------------------ 기록
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        synchronized (this) {
            Info record = get(player.getUniqueId());
            record.name = player.getName();
            record.lastJoin = System.currentTimeMillis();
            if (record.firstSeen == 0) record.firstSeen = record.lastJoin;
            record.staff = player.hasPermission(Access.VIEW);
            dirty = true;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { left(event.getPlayer()); }

    private synchronized void left(Player player) {
        Info record = get(player.getUniqueId());
        record.lastQuit = System.currentTimeMillis();
        if (record.lastJoin > 0) record.played += Math.max(0, record.lastQuit - record.lastJoin);
        record.staff = player.hasPermission(Access.VIEW);
        dirty = true;
    }

    /** @param killer 플레이어가 죽였으면 그 사람, 아니면 null. @param cause 플레이어가 아닐 때의 원인 */
    public synchronized void died(UUID victim, Player killer, String cause) {
        Info lost = get(victim);
        lost.deaths++;
        lost.gameDeaths++;
        fight(lost, "death", killer == null ? cause : killer.getName());
        if (killer != null && !killer.getUniqueId().equals(victim)) {
            Info won = get(killer.getUniqueId());
            won.kills++;
            won.gameKills++;
            fight(won, "kill", lost.name);
        }
        dirty = true;
    }

    private static void fight(Info player, String kind, String other) {
        player.fights.add(new Fight(System.currentTimeMillis(), kind, other));
        while (player.fights.size() > EVENTS) player.fights.removeFirst();
    }

    synchronized void mined(UUID id, String ore) {
        get(id).mined.merge(ore, 1, Integer::sum);
        dirty = true;
    }

    synchronized void suspected(UUID id) {
        get(id).suspicions++;
        dirty = true;
    }

    /** 새 게임을 시작할 때 이번 게임의 기록만 지움 */
    public synchronized void newGame() {
        for (Info player : players.values()) {
            player.gameKills = 0;
            player.gameDeaths = 0;
        }
        dirty = true;
    }

    // ------------------------------------------------------------ 저장
    /** 30초마다 호출. 바뀐 것이 있을 때만 저장 */
    public void flush() {
        if (dirty) Scheduler.runAsync(darkforest.plugin(), this::save);
    }

    private synchronized void save() {
        if (!dirty) return;
        Data data = new Data();
        players.forEach((id, player) -> data.players.put(id.toString(), player));
        if (file.save(data)) dirty = false;
    }

    public void shutdown() {
        for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) left(player);
        save();
    }
}
