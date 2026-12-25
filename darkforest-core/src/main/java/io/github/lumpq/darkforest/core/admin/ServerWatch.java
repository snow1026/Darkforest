package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

/** 플러그인의 오류와 서버 렉을 Discord 관리자 채널로 알립니다. */
public final class ServerWatch {
    private static final String PACKAGE = "io.github.lumpq.darkforest";

    private final DarkforestImpl darkforest;
    private final Handler handler = new Handler() {
        @Override public void publish(LogRecord record) { error(record); }
        @Override public void flush() {}
        @Override public void close() {}
    };
    /** 오류의 종류 → 다시 알릴 수 있는 시각과 그사이 반복된 횟수 */
    private final Map<String, long[]> known = new HashMap<>();
    /** 20틱마다 잰 시각(나노초) */
    private final Deque<Long> ticks = new ArrayDeque<>();
    private long startedAt = System.nanoTime();
    private boolean lagging;

    public ServerWatch(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }
    private long millis(String path, String fallback) { return Durations.parse(config().getString(path, fallback), Duration.ZERO).toMillis(); }

    public void start() {
        darkforest.plugin().getLogger().addHandler(handler);
        Bukkit.getLogger().addHandler(handler); // 이벤트를 처리하다 난 오류는 서버의 로그로 나옴
    }

    public void stop() {
        darkforest.plugin().getLogger().removeHandler(handler);
        Bukkit.getLogger().removeHandler(handler);
    }

    // ------------------------------------------------------------ 오류
    private void error(LogRecord record) {
        Throwable thrown = record.getThrown();
        if (record.getLevel().intValue() < Level.SEVERE.intValue() && (thrown == null || record.getLevel().intValue() < Level.WARNING.intValue())) return;
        boolean own = darkforest.plugin().getLogger().getName().equals(record.getLoggerName());
        if (!own && !ours(thrown) && !String.valueOf(record.getMessage()).contains(darkforest.plugin().getName())) return;
        String text = describe(String.valueOf(record.getMessage()), thrown);
        String key = thrown == null ? text : text.substring(text.indexOf('\n') + 1);
        long repeated;
        synchronized (known) {
            long now = System.currentTimeMillis();
            long[] before = known.get(key);
            if (before != null && before[0] > now) {
                before[1]++;
                return;
            }
            repeated = before == null ? 0 : before[1];
            if (known.size() > 200) known.clear();
            known.put(key, new long[]{now + Math.max(60_000, millis("admin.errors.repeat-after", "10m")), 0});
        }
        if (!config().getBoolean("admin.errors.enabled", true) || darkforest.alerts() == null) return;
        darkforest.alerts().send("errors", "⚠️ **플러그인 오류**" + (repeated > 0 ? " (그사이 " + repeated + "번 더 반복)" : "") + "\n```\n" + text.replace("```", "'''") + "\n```자세한 내용은 서버 로그를 확인하세요.");
    }

    private static boolean ours(Throwable thrown) {
        for (Throwable cause = thrown; cause != null; cause = cause.getCause()) for (StackTraceElement frame : cause.getStackTrace()) if (frame.getClassName().startsWith(PACKAGE)) return true;
        return false;
    }

    /** 메시지, 가장 안쪽 원인, 이 플러그인의 첫 번째 위치 */
    static String describe(String message, Throwable thrown) {
        String first = message.lines().findFirst().orElse("");
        StringBuilder out = new StringBuilder(first.length() > 300 ? first.substring(0, 300) + "…" : first);
        if (thrown == null) return out.toString();
        Throwable cause = thrown;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String reason = String.valueOf(cause).lines().findFirst().orElse("");
        out.append('\n').append(reason.length() > 300 ? reason.substring(0, 300) + "…" : reason);
        for (StackTraceElement frame : cause.getStackTrace()) {
            if (!frame.getClassName().startsWith(PACKAGE)) continue;
            out.append("\n  ").append(frame.getClassName().substring(PACKAGE.length() + 1)).append('.').append(frame.getMethodName()).append(':').append(frame.getLineNumber());
            break;
        }
        return out.toString();
    }

    // ------------------------------------------------------------ 렉
    /** 20틱마다 전역 작업에서 호출. Folia에서는 전역 구역의 틱만 잼 */
    public void tick() { tick(System.nanoTime()); }

    private synchronized void tick(long now) {
        long before = ticks.isEmpty() ? now : ticks.peekLast();
        ticks.addLast(now);
        long window = Math.max(5_000, millis("admin.lag.duration", "30s")) * 1_000_000;
        while (ticks.size() > 2 && ticks.peekFirst() < now - window) ticks.removeFirst();
        if (!config().getBoolean("admin.lag.enabled", true) || now - startedAt < 60_000_000_000L) return; // 서버를 켠 직후는 원래 느림
        long gap = (now - before) / 1_000_000;
        long freeze = millis("admin.lag.freeze", "10s");
        if (freeze > 0 && gap >= freeze + 1000) {
            alert("🧊 서버가 약 " + (gap - 1000) / 1000 + "초 동안 멈췄습니다. " + load());
            ticks.clear(); // 한 번 멈춘 것을 느린 상태로 다시 알리지 않음
            ticks.addLast(now);
            return;
        }
        double limit = config().getDouble("admin.lag.tps", 15);
        double tps = tps(ticks);
        if (!lagging && now - ticks.peekFirst() >= window * 9 / 10 && tps < limit) {
            lagging = true;
            alert("🐌 서버가 느립니다. 최근 평균 " + round(tps) + " TPS (정상 20). " + load());
        } else if (lagging && tps >= Math.min(19, limit + 2)) {
            lagging = false;
            alert("✅ 서버 속도가 돌아왔습니다. " + round(tps) + " TPS");
        }
    }

    /** 20틱 간격으로 잰 시각으로 계산한 초당 틱 */
    static double tps(Deque<Long> ticks) {
        if (ticks.size() < 2) return 20;
        double seconds = (ticks.peekLast() - ticks.peekFirst()) / 1e9;
        return seconds <= 0 ? 20 : Math.min(20, (ticks.size() - 1) * 20 / seconds);
    }

    /** 관리자 화면에 보여 줄 최근 속도 */
    public synchronized double tps() { return tps(ticks); }

    private static double round(double value) { return Math.round(value * 10) / 10d; }

    private static String load() {
        Runtime runtime = Runtime.getRuntime();
        return "접속 " + Bukkit.getOnlinePlayers().size() + "명, 메모리 " + (runtime.totalMemory() - runtime.freeMemory()) * 100 / runtime.maxMemory() + "%";
    }

    private void alert(String text) {
        darkforest.plugin().getLogger().warning(text.substring(text.indexOf(' ') + 1));
        darkforest.alerts().send("lag", text);
    }
}
