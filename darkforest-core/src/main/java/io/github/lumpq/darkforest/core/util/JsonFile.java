package io.github.lumpq.darkforest.core.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** 상태를 저장하는 JSON 파일 하나입니다. 읽지 못한 파일은 덮어쓰지 않도록 이름을 바꿔 보관합니다. */
public final class JsonFile<T> {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path path;
    private final Class<T> type;
    private final Supplier<T> empty;
    private final Logger logger;

    public JsonFile(Path path, Class<T> type, Supplier<T> empty, Logger logger) {
        this.path = path;
        this.type = type;
        this.empty = empty;
        this.logger = logger;
    }

    public synchronized T load() {
        if (!Files.exists(path)) return empty.get();
        try {
            T value = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), type);
            return value == null ? empty.get() : value;
        } catch (IOException | RuntimeException e) {
            Path broken = path.resolveSibling(path.getFileName() + ".broken-" + System.currentTimeMillis());
            try {
                Files.move(path, broken);
            } catch (IOException ignored) { }
            logger.severe(path.getFileName() + " 을(를) 읽지 못해 새로 시작합니다. 원본은 " + broken.getFileName() + " 에 있습니다: " + e.getMessage());
            return empty.get();
        }
    }

    /** @return 저장했으면 true */
    public synchronized boolean save(T value) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(value), StandardCharsets.UTF_8);
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.severe(path.getFileName() + " 을(를) 저장하지 못했습니다: " + e.getMessage());
            return false;
        }
    }

    public synchronized void delete() {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            logger.warning(path.getFileName() + " 을(를) 지우지 못했습니다: " + e.getMessage());
        }
    }
}
