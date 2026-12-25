package io.github.lumpq.darkforest.core.backup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class BackupArchiveTest {
    @TempDir Path folder;

    private void write(String path, String text) throws IOException {
        Files.createDirectories(folder.resolve(path).getParent());
        Files.writeString(folder.resolve(path), text);
    }

    private String read(String path) throws IOException { return Files.readString(folder.resolve(path)); }

    @Test
    void restoresDataButKeepsAvatarsAndConfigs() throws IOException {
        write("family/까마귀.json", "old");
        write("info/avatars/a.json", "old");
        write("info/players.json", "old");
        write("team.yml", "old");
        write("pack/image.png", "x");
        BackupArchive archive = new BackupArchive(folder);
        BackupArchive.Entry entry = archive.create("manual");
        write("family/까마귀.json", "new");
        write("family/늑대.json", "new");
        write("info/avatars/a.json", "new");
        write("team.yml", "new");
        archive.schedule(entry.name(), false);
        assertEquals(entry.name(), archive.scheduled());
        BackupArchive.Entry safety = archive.applyScheduled();
        assertEquals("old", read("family/까마귀.json"));
        assertFalse(Files.exists(folder.resolve("family/늑대.json")), "백업 뒤에 생긴 가문은 사라짐");
        assertEquals("new", read("info/avatars/a.json"), "인벤토리가 복사되지 않도록 아바타는 그대로");
        assertEquals("new", read("team.yml"));
        assertNull(archive.scheduled());

        archive.schedule(safety.name(), true); // 복원하기 전으로 다시 되돌림
        archive.applyScheduled();
        assertEquals("new", read("family/늑대.json"));

        archive.schedule(entry.name(), true);
        archive.applyScheduled();
        assertEquals("old", read("team.yml"));
    }

    @Test
    void brokenBackupLeavesDataUntouched() throws IOException {
        write("family/a.json", "now");
        write("backups/manual-20260101-000000.zip", "not a zip");
        BackupArchive archive = new BackupArchive(folder);
        assertThrows(IOException.class, () -> archive.schedule("manual-20260101-000000.zip", false));
        assertThrows(IOException.class, () -> archive.schedule("../evil.zip", false));
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(folder.resolve("backups/manual-20260101-000001.zip")))) {
            zip.putNextEntry(new ZipEntry("family/../../evil.json"));
            zip.write(1);
        }
        archive.schedule("manual-20260101-000001.zip", false);
        assertThrows(IOException.class, archive::applyScheduled);
        assertEquals("now", read("family/a.json"));
    }

    @Test
    void failedRestorePutsOriginalDataBack() throws IOException {
        write("family/a.json", "old");
        write("game/state.json", "old");
        write("items.yml", "old");
        BackupArchive archive = new BackupArchive(folder);
        BackupArchive.Entry entry = archive.create("manual");
        write("family/a.json", "new");
        write("family/b.json", "new");
        write("game/state.json", "new");
        Files.delete(folder.resolve("items.yml"));
        write("items.yml/keep", "x"); // 비어 있지 않은 폴더라 파일로 바꿀 수 없음
        archive.schedule(entry.name(), true);
        IOException error = assertThrows(IOException.class, archive::applyScheduled);
        assertFalse(error instanceof BackupArchive.BrokenRestoreException);
        assertEquals("new", read("family/a.json"));
        assertEquals("new", read("family/b.json"));
        assertEquals("new", read("game/state.json"));
        assertEquals("x", read("items.yml/keep"));
        assertFalse(Files.exists(folder.resolve("backups/restoring")));
    }

    @Test
    void restoreInterruptedByCrashIsRolledBackOnNextStart() throws IOException {
        // a는 이미 바뀌었고, b는 아직이며, c는 백업에만 있던 파일이 들어온 상태
        write("family/a.json", "restored");
        write("family/c.json", "restored");
        write("backups/restoring/new/family/b.json", "restored");
        write("backups/restoring/old/family/a.json", "now");
        write("backups/restoring/old/family/b.json", "now");
        write("backups/restoring/files.txt", "family/a.json\nfamily/b.json\nfamily/c.json\n");
        BackupArchive archive = new BackupArchive(folder);
        assertTrue(archive.recover());
        assertEquals("now", read("family/a.json"));
        assertEquals("now", read("family/b.json"));
        assertFalse(Files.exists(folder.resolve("family/c.json")));
        assertFalse(Files.exists(folder.resolve("backups/restoring")));
        assertFalse(archive.recover());
    }

    @Test
    void finishedRestoreIsNotRolledBack() throws IOException {
        write("family/a.json", "restored");
        write("backups/restoring/old/family/a.json", "before"); // 끝난 뒤 정리하다가 멈춤
        assertFalse(new BackupArchive(folder).recover());
        assertEquals("restored", read("family/a.json"));
        assertFalse(Files.exists(folder.resolve("backups/restoring")));
    }

    @Test
    void keepsOriginalsWhenRollbackFails() throws IOException {
        write("team.yml/keep", "x");
        write("backups/restoring/old/team.yml", "now");
        write("backups/restoring/files.txt", "team.yml\n");
        BackupArchive archive = new BackupArchive(folder);
        assertThrows(BackupArchive.BrokenRestoreException.class, archive::recover);
        assertEquals("now", read("backups/restoring/old/team.yml"));
        Files.delete(folder.resolve("team.yml/keep")); // 원인을 고치면 이어서 되돌림
        assertTrue(archive.recover());
        assertEquals("now", read("team.yml"));
    }

    @Test
    void prunesOnlyOldAutomaticBackups() throws IOException {
        for (int i = 0; i < 5; i++) write("backups/auto-2026010" + (i + 1) + "-000000.zip", "x");
        write("backups/manual-20250101-000000.zip", "x");
        BackupArchive archive = new BackupArchive(folder);
        archive.prune("auto", 2);
        assertEquals(java.util.List.of("auto-20260105-000000.zip", "auto-20260104-000000.zip", "manual-20250101-000000.zip"), archive.list().stream().map(BackupArchive.Entry::name).toList());
    }
}
