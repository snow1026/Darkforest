package io.github.lumpq.darkforest.core.backup;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * plugins/Darkforest의 데이터와 설정을 주기적으로 압축해 둡니다. 복원은 실행 중인 데이터와 섞이지 않도록 다음에 서버를 켤 때
 * 적용합니다. 월드와 플레이어 인벤토리는 포함하지 않습니다.
 */
public final class BackupService {
    /** 백업을 만든 이유. 파일 이름 앞에 붙으며 AUTO만 오래된 것부터 지움 */
    public enum Kind { AUTO, MANUAL, GAME, RESTORE }

    private final JavaPlugin plugin;
    private final BackupArchive archive;
    private long nextAt;
    private boolean running;
    private CompletableFuture<BackupArchive.Entry> last = CompletableFuture.completedFuture(null);

    public BackupService(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
        this.archive = new BackupArchive(plugin.getDataFolder().toPath());
        reload();
    }

    private FileConfiguration config() { return plugin.getConfig(); }
    public BackupArchive archive() { return archive; }
    private Duration interval() { return Durations.parse(config().getString("backup.interval", "1h"), Duration.ofHours(1)); }

    public void reload() { nextAt = System.currentTimeMillis() + Math.max(60_000, interval().toMillis()); }

    /** 1초마다 전역 작업에서 호출 */
    public void tick() {
        if (!config().getBoolean("backup.enabled", true) || interval().isZero() || System.currentTimeMillis() < nextAt) return;
        reload();
        create(Kind.AUTO);
    }

    /** 다음 자동 백업까지 남은 시간. 꺼져 있으면 음수 */
    public long untilNext() { return config().getBoolean("backup.enabled", true) && !interval().isZero() ? Math.max(0, nextAt - System.currentTimeMillis()) : -1; }

    /**
     * 게임을 시작하기 직전이나 끝낸 뒤에 호출합니다. 다른 백업을 만드는 중이면 끝날 때까지 기다립니다.
     *
     * @return 백업을 다 만들었거나 만들 필요가 없으면 완료. 만들지 못했으면 예외로 완료
     */
    public CompletableFuture<?> gameChanged() {
        if (!config().getBoolean("backup.enabled", true) || !config().getBoolean("backup.on-game-change", true)) return CompletableFuture.completedFuture(null);
        return createNext(Kind.GAME);
    }

    /** 되돌리기 전의 상태를 백업. 다른 백업을 만드는 중이면 기다림 */
    CompletableFuture<BackupArchive.Entry> safety() { return createNext(Kind.RESTORE); }

    private synchronized CompletableFuture<BackupArchive.Entry> createNext(Kind kind) {
        if (!running) return create(kind);
        return last.handle((entry, error) -> null).thenCompose(ignored -> createNext(kind));
    }

    /** @return 만든 백업. 실패하면 예외로 완료 */
    public synchronized CompletableFuture<BackupArchive.Entry> create(Kind kind) {
        CompletableFuture<BackupArchive.Entry> result = new CompletableFuture<>();
        if (running) {
            result.completeExceptionally(new IOException("이미 백업을 만드는 중입니다."));
            return result;
        }
        running = true;
        last = result;
        // 창고와 상태는 바뀔 때마다 임시 파일을 거쳐 저장되므로 언제 읽어도 온전함
        Scheduler.runAsync(plugin, () -> {
                try {
                    BackupArchive.Entry entry = archive.create(kind.name().toLowerCase(java.util.Locale.ROOT));
                    if (kind == Kind.AUTO) archive.prune("auto", Math.max(1, config().getInt("backup.keep", 48)));
                    done();
                    result.complete(entry);
                } catch (IOException | RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "백업을 만들지 못했습니다.", e);
                    done();
                    result.completeExceptionally(e);
                }
        });
        return result;
    }

    private synchronized void done() { running = false; }

    public List<BackupArchive.Entry> list() {
        try {
            return archive.list();
        } catch (IOException e) {
            plugin.getLogger().warning("백업 목록을 읽지 못했습니다: " + e.getMessage());
            return List.of();
        }
    }

    /** 다음에 서버를 켤 때 복원하도록 예약 */
    public void schedule(String name, boolean configs) throws IOException { archive.schedule(name, configs); }
    public boolean cancel() throws IOException { return archive.cancel(); }
    /** 예약된 백업 이름. 없으면 null */
    public String scheduled() { return archive.scheduled(); }

    /** 서버를 켤 때 설정과 데이터를 읽기 전에 호출 */
    public static void restoreScheduled(JavaPlugin plugin) {
        Path folder = plugin.getDataFolder().toPath();
        if (!Files.isDirectory(folder)) return;
        BackupArchive archive = new BackupArchive(folder);
        try {
            if (archive.recover()) plugin.getLogger().warning("지난번에 백업을 복원하다가 멈춰서 복원하기 전 데이터로 되돌렸습니다.");
        } catch (BackupArchive.BrokenRestoreException e) {
            throw broken(e);
        }
        String name = archive.scheduled();
        if (name == null) return;
        try {
            BackupArchive.Entry safety = archive.applyScheduled();
            plugin.getLogger().info("백업 " + name + " 을(를) 복원했습니다. 복원하기 전 데이터는 " + safety.name() + " 에 있습니다.");
        } catch (BackupArchive.BrokenRestoreException e) {
            throw broken(e);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "백업 " + name + " 을(를) 복원하지 못했습니다. 예약을 취소하고 지금 데이터로 시작합니다.", e);
            try {
                archive.cancel();
            } catch (IOException ignored) { }
        }
    }

    /** 섞인 데이터로 게임을 진행하면 되돌릴 수 없으므로 플러그인을 켜지 않음 */
    private static IllegalStateException broken(BackupArchive.BrokenRestoreException e) {
        return new IllegalStateException("백업을 복원하다가 실패했고 원래 데이터로 되돌리지도 못했습니다. 디스크 용량과 plugins/Darkforest 폴더의 권한을 확인하고 서버를 다시 켜면 이어서 되돌립니다. "
                + "backups/restoring 폴더에 원래 데이터가 있으니 지우지 마세요.", e);
    }
}
