package io.github.lumpq.darkforest.core.enhance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class EnhanceLogWriterTest {
    @TempDir
    Path tempDir;

    @Test
    void rotatesLogsWithinConfiguredBackupCount() throws Exception {
        Path file = tempDir.resolve("enhance-log.txt");

        EnhanceLogWriter.append(file, "one\n", 4, 2);
        EnhanceLogWriter.append(file, "two\n", 4, 2);
        EnhanceLogWriter.append(file, "three\n", 4, 2);

        assertEquals("three\n", Files.readString(file));
        assertEquals("two\n", Files.readString(tempDir.resolve("enhance-log.txt.1")));
        assertEquals("one\n", Files.readString(tempDir.resolve("enhance-log.txt.2")));
        assertFalse(Files.exists(tempDir.resolve("enhance-log.txt.3")));
    }
}