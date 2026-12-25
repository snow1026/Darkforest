package io.github.lumpq.darkforest.core.enhance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

final class EnhanceLogWriter {
    private static final Object LOCK = new Object();

    private EnhanceLogWriter() {}

    static void append(Path file, String line, long maxBytes, int maxFiles) throws IOException {
        synchronized (LOCK) {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            byte[] data = line.getBytes(StandardCharsets.UTF_8);
            if (Files.exists(file) && Files.size(file) + data.length > maxBytes) rotate(file, maxFiles);
            Files.write(file, data, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
    }

    private static void rotate(Path file, int maxFiles) throws IOException {
        if (maxFiles <= 0) {
            Files.deleteIfExists(file);
            return;
        }
        Files.deleteIfExists(archive(file, maxFiles));
        for (int i = maxFiles - 1; i >= 1; i--) {
            Path source = archive(file, i);
            if (Files.exists(source)) Files.move(source, archive(file, i + 1), StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(file, archive(file, 1), StandardCopyOption.REPLACE_EXISTING);
    }

    private static Path archive(Path file, int index) {
        return file.resolveSibling(file.getFileName() + "." + index);
    }
}
