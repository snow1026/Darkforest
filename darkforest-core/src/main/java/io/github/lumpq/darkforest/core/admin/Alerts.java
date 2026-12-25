package io.github.lumpq.darkforest.core.admin;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Discord의 관리자 채널로 보내는 알림입니다. 한꺼번에 많이 생겨도 Discord의 제한에 걸리지 않도록 몇 초씩 모아서 보내고,
 * 봇이 연결되기 전의 알림은 연결된 뒤에 보냅니다.
 */
public final class Alerts {
    private static final int LIMIT = 1900;
    private static final int QUEUE = 60;
    private static final int EVERY = 3;

    private final DarkforestImpl darkforest;
    private final Deque<String> queue = new ArrayDeque<>();
    private int dropped;
    private int ticks;

    public Alerts(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private FileConfiguration config() { return darkforest.plugin().getConfig(); }

    /** @param kind admin.discord 아래의 스위치: log, suspicion, errors, lag */
    public void send(String kind, String message) {
        if (!config().getBoolean("admin.discord.enabled", true) || !config().getBoolean("admin.discord." + kind, true) || darkforest.auth() == null || !darkforest.auth().discordConfigured()) return;
        String token = config().getString("auth.discord.token", "");
        push(token.isBlank() ? message : message.replace(token, "(토큰 가림)"));
    }

    void push(String safe) {
        synchronized (queue) {
            queue.addLast(safe.length() > LIMIT ? safe.substring(0, LIMIT) + "…" : safe);
            if (queue.size() > QUEUE) {
                queue.removeFirst();
                dropped++;
            }
        }
    }

    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        if (++ticks % EVERY != 0 || darkforest.auth() == null || !darkforest.auth().botConnected()) return;
        String message = next();
        if (message != null) darkforest.auth().sendAdmin(message);
    }

    /** 한 메시지에 들어가는 만큼 꺼냄. 없으면 null */
    String next() {
        synchronized (queue) {
            if (queue.isEmpty()) return null;
            StringBuilder out = new StringBuilder();
            if (dropped > 0) out.append("(너무 많아 ").append(dropped).append("건을 생략했습니다)");
            dropped = 0;
            while (!queue.isEmpty() && out.length() + queue.peekFirst().length() + 1 <= LIMIT + 60) out.append(out.isEmpty() ? "" : "\n").append(queue.removeFirst());
            return out.toString();
        }
    }
}
