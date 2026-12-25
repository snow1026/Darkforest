package io.github.lumpq.darkforest.core.admin;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AdminToolsTest {
    @Test
    void recordsOnlyCommandsThatChangeSomething() {
        List<String> extra = List.of("give", "gamemode");
        assertEquals("df family remove 늑대", AuditLog.recorded("/df family remove 늑대", extra));
        assertEquals("darkforest:df stop", AuditLog.recorded("/darkforest:df stop", extra));
        assertEquals("minecraft:give a diamond", AuditLog.recorded("minecraft:give a diamond", extra));
        assertEquals("df rules send all", AuditLog.recorded("/df rules send all", extra));
        for (String line : List.of("/df", "/df status", "/df family list", "/df 관리자", "/df rules", "/df rules show 3", "/df pylon 목록", "/df log 늑대", "/msg a give", "/df inspect a")) assertNull(AuditLog.recorded(line, extra), line);
    }

    @Test
    void suspectsOnlyUnusualOreRatio() {
        List<MiningWatch.Dig> digs = new ArrayList<>();
        for (int i = 0; i < 300; i++) digs.add(new MiningWatch.Dig(i, i % 8 == 0 ? "diamond" : ""));
        MiningWatch.Finding finding = MiningWatch.judge(digs, "diamond", 120, 32, 8);
        assertEquals(38, finding.amount());
        assertEquals(300, finding.total());
        assertNull(MiningWatch.judge(digs.subList(0, 100), "diamond", 120, 5, 8), "캔 블록이 너무 적으면 판단하지 않음");
        for (int i = 0; i < 1000; i++) digs.add(new MiningWatch.Dig(i, ""));
        assertNull(MiningWatch.judge(digs, "diamond", 120, 32, 8), "돌을 많이 캤으면 정상");
    }

    @Test
    void measuresTicksPerSecond() {
        Deque<Long> ticks = new ArrayDeque<>();
        for (int i = 0; i <= 30; i++) ticks.add(i * 1_000_000_000L);
        assertEquals(20, ServerWatch.tps(ticks), 0.01);
        ticks.clear();
        for (int i = 0; i <= 15; i++) ticks.add(i * 2_000_000_000L);
        assertEquals(10, ServerWatch.tps(ticks), 0.01);
        assertEquals(20, ServerWatch.tps(new ArrayDeque<>()));
    }

    @Test
    void describesInnermostCause() {
        String text = ServerWatch.describe("작업 실패\n둘째 줄", new RuntimeException("바깥", new IllegalStateException("안쪽")));
        assertTrue(text.startsWith("작업 실패\njava.lang.IllegalStateException: 안쪽\n  core.admin.AdminToolsTest.describesInnermostCause:"), text);
        assertEquals("경고", ServerWatch.describe("경고", null));
    }

    @Test
    void storageChangesFromInventoryDifference() {
        assertEquals("뺌: diamond 3 / 넣음: dirt 5", StorageAudit.changes(Map.of("dirt", 5, "stone", 1), Map.of("diamond", 3, "stone", 1)));
        assertEquals("", StorageAudit.changes(Map.of("dirt", 5), Map.of("dirt", 5)));
    }

    @Test
    void alertsAreGroupedWithinDiscordLimit() {
        Alerts alerts = new Alerts(null);
        for (int i = 0; i < 80; i++) alerts.push(i + " " + "가".repeat(100));
        alerts.push("나".repeat(5000));
        String all = "";
        int messages = 0;
        for (String message = alerts.next(); message != null; message = alerts.next(), messages++) {
            assertTrue(message.length() <= 2000);
            all += message + "\n";
        }
        assertTrue(messages > 1 && messages < 10);
        assertTrue(all.startsWith("(너무 많아 21건을 생략했습니다)"), all.substring(0, 40));
        assertTrue(all.contains("79 가"));
    }
}
