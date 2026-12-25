package io.github.lumpq.darkforest.bootstrap;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** 모듈별 시작 결과를 모아 콘솔과 {@code /darkforest status}에 보여 줍니다. */
final class StartupReport {
    enum State { OK, OFF, WARN, FAIL, SKIP }

    record Outcome(State state, String summary, List<String> lines) {
        static Outcome ok(String summary, String... lines) { return new Outcome(State.OK, summary, List.of(lines)); }
        static Outcome off(String summary, String... lines) { return new Outcome(State.OFF, summary, List.of(lines)); }
        static Outcome warn(String summary, String... lines) { return new Outcome(State.WARN, summary, List.of(lines)); }
        static Outcome skip(String summary, String... lines) { return new Outcome(State.SKIP, summary, List.of(lines)); }
        static Outcome of(boolean warn, String summary, List<String> lines) {
            return new Outcome(warn ? State.WARN : State.OK, summary, List.copyOf(lines));
        }
    }

    @FunctionalInterface
    interface Step {
        Outcome run() throws Exception;
    }

    private record Status(String module, Outcome outcome, long millis) {}

    /** 시작 중 이 플러그인 로거로 나온 경고와 오류를 모읍니다. */
    private static final class Capture extends Handler {
        private final List<String> lines = new CopyOnWriteArrayList<>();
        private volatile boolean suppressed;

        @Override
        public void publish(LogRecord record) {
            if (record == null || suppressed || record.getLevel().intValue() < Level.WARNING.intValue()) return;
            String prefix = record.getLevel().intValue() >= Level.SEVERE.intValue() ? "[오류] " : "[경고] ";
            lines.add(prefix + record.getMessage());
        }

        @Override public void flush() {}
        @Override public void close() {}
    }

    private static final String LINE = "-".repeat(64);
    private static final int MAX_CAPTURED = 30;

    private final JavaPlugin plugin;
    private final Logger log;
    private final Capture capture = new Capture();
    private final List<Status> statuses = new ArrayList<>();
    private final long started = System.nanoTime();
    private int printed;

    StartupReport(JavaPlugin plugin) {
        this.plugin = plugin;
        this.log = plugin.getLogger();
        log.addHandler(capture);
    }

    /** 모듈 하나를 시작합니다. 예외가 나도 다음 모듈을 시작할 수 있도록 결과만 기록합니다. */
    boolean run(String module, Step step) {
        long start = System.nanoTime();
        try {
            statuses.add(new Status(module, step.run(), millisSince(start)));
            return true;
        } catch (Exception | LinkageError e) {
            muted(() -> log.log(Level.SEVERE, module + " 초기화 실패", e));
            statuses.add(new Status(module, new Outcome(State.FAIL, summary(e), List.of()), millisSince(start)));
            return false;
        }
    }

    void print(boolean aborted) {
        muted(() -> {
            log.info(LINE);
            log.info(" Darkforest v" + plugin.getPluginMeta().getVersion() + " 시작 보고서" + (aborted ? " (시작 중단)" : ""));
            for (Status status : statuses) {
                Outcome outcome = status.outcome();
                String text = " [" + label(outcome.state()) + "] " + status.module() + ": " + outcome.summary() + " (" + status.millis() + "ms)";
                switch (outcome.state()) {
                    case FAIL -> log.severe(text);
                    case WARN -> log.warning(text);
                    default -> log.info(text);
                }
                for (String line : outcome.lines()) log.info("         · " + line);
            }
            StringBuilder counts = new StringBuilder(" 요약:");
            for (State state : State.values()) {
                counts.append(' ').append(label(state)).append(' ')
                        .append(statuses.stream().filter(status -> status.outcome().state() == state).count());
            }
            log.info(counts + " / " + millisSince(started) + "ms");
            log.info(LINE);
        });
    }

    /** 이전에 출력하지 않은 경고와 오류, 추가 안내를 출력합니다. */
    void followUp(String title, List<String> infos, List<String> warnings) {
        muted(() -> {
            List<String> captured = List.copyOf(capture.lines);
            List<String> fresh = captured.subList(printed, captured.size());
            printed = captured.size();
            if (infos.isEmpty() && warnings.isEmpty() && fresh.isEmpty()) return;
            log.info(" [" + title + "]");
            infos.forEach(line -> log.info("         · " + line));
            warnings.forEach(line -> log.warning("         · " + line));
            fresh.stream().limit(MAX_CAPTURED).forEach(line -> log.warning("         · " + line));
            if (fresh.size() > MAX_CAPTURED) log.warning("         · 외 " + (fresh.size() - MAX_CAPTURED) + "건 (위 로그 참고)");
        });
    }

    void close() {
        log.removeHandler(capture);
    }

    void send(CommandSender sender) {
        sender.sendMessage(Component.text("Darkforest 시작 보고서", NamedTextColor.GOLD));
        for (Status status : statuses) {
            Outcome outcome = status.outcome();
            NamedTextColor color = switch (outcome.state()) {
                case OK -> NamedTextColor.GREEN;
                case WARN -> NamedTextColor.YELLOW;
                case FAIL -> NamedTextColor.RED;
                case OFF, SKIP -> NamedTextColor.GRAY;
            };
            sender.sendMessage(Component.text("[" + label(outcome.state()) + "] ", color)
                    .append(Component.text(status.module() + ": " + outcome.summary(), NamedTextColor.WHITE)));
            for (String line : outcome.lines()) sender.sendMessage(Component.text("  · " + line, NamedTextColor.GRAY));
        }
    }

    static String summary(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String text = error.getClass().getSimpleName() + ": " + error.getMessage();
        return root == error ? text : text + " (원인: " + root.getClass().getSimpleName() + ": " + root.getMessage() + ")";
    }

    private void muted(Runnable output) {
        capture.suppressed = true;
        try {
            output.run();
        } finally {
            capture.suppressed = false;
        }
    }

    private static String label(State state) {
        return switch (state) {
            case OK -> "정상";
            case OFF -> "비활성";
            case WARN -> "경고";
            case FAIL -> "실패";
            case SKIP -> "건너뜀";
        };
    }

    private static long millisSince(long nanos) {
        return (System.nanoTime() - nanos) / 1_000_000L;
    }
}
