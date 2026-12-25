package io.github.lumpq.darkforest.core.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PackBuilderTest {
    @TempDir
    Path tempDir;

    @Test
    void sha1StreamsFileContents() throws Exception {
        Path file = tempDir.resolve("pack.zip");
        byte[] content = new byte[2 * 1024 * 1024];
        for (int i = 0; i < content.length; i++) content[i] = (byte) (i * 31);
        Files.write(file, content);

        String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(content));
        assertEquals(expected, PackBuilder.sha1(file));
    }
}