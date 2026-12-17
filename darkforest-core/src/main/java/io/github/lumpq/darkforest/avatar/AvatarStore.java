package io.github.lumpq.darkforest.avatar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.lumpq.darkforest.platform.PlatformItems;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/** plugins/Darkforest/info/avatars/<uuid>.json */
public final class AvatarStore {
    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path dir;
    private final Logger logger;
    /** 읽지 못한 파일의 주인. 아이템 유실/복사를 막기 위해 접속을 막습니다. */
    private final Set<UUID> broken = ConcurrentHashMap.newKeySet();

    public AvatarStore(File dataFolder, Logger logger) {
        this.dir = dataFolder.toPath().resolve("info").resolve("avatars");
        this.logger = logger;
    }

    public boolean isBroken(UUID uuid) {
        return broken.contains(uuid);
    }

    public List<AvatarData> loadAll() {
        broken.clear();
        List<AvatarData> result = new ArrayList<>();
        File[] files = dir.toFile().listFiles((_, n) -> n.endsWith(".json"));
        if (files == null) return result;
        for (File file : files) {
            UUID uuid;
            try {
                uuid = UUID.fromString(file.getName().substring(0, file.getName().length() - 5));
            } catch (IllegalArgumentException e) {
                logger.warning("알 수 없는 아바타 파일: " + file.getName());
                continue;
            }
            try {
                AvatarData data = gson.fromJson(
                        Files.readString(file.toPath(), StandardCharsets.UTF_8), AvatarData.class);
                if (data == null || data.items == null || !uuid.toString().equals(data.uuid)) {
                    throw new IOException("내용이 올바르지 않습니다");
                }
                data.stacks = new ItemStack[AvatarData.SIZE];
                for (int i = 0; i < AvatarData.SIZE && i < data.items.length; i++) {
                    if (data.items[i] != null) {
                        data.stacks[i] = PlatformItems.deserialize(Base64.getDecoder().decode(data.items[i]));
                    }
                }
                result.add(data);
            } catch (Exception e) {
                broken.add(uuid);
                logger.severe("아바타 데이터를 읽지 못했습니다. 해당 플레이어의 접속을 막습니다: "
                        + file.getName() + " (" + e.getMessage() + ")");
            }
        }
        return result;
    }

    /** 임시 파일에 쓰고 디스크에 반영한 뒤 교체합니다. 실패하면 false */
    public boolean save(AvatarData data) {
        try {
            data.items = new String[AvatarData.SIZE];
            for (int i = 0; i < AvatarData.SIZE; i++) {
                ItemStack item = data.stacks[i];
                if (!PlatformItems.isEmpty(item)) {
                    data.items[i] = Base64.getEncoder().encodeToString(PlatformItems.serialize(item));
                }
            }
            Files.createDirectories(dir);
            Path target = dir.resolve(data.uuid + ".json");
            Path temp = dir.resolve(data.uuid + ".tmp");
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = StandardCharsets.UTF_8.encode(gson.toJson(data));
                while (buffer.hasRemaining()) {
                    if (channel.write(buffer) < 0) {
                        throw new IOException("파일 쓰기 실패");
                    }
                }
                channel.force(true);
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            logger.severe("아바타 저장 실패 (" + data.name + "): " + e.getMessage());
            return false;
        }
    }

    public void delete(UUID uuid) {
        try {
            Files.deleteIfExists(dir.resolve(uuid + ".json"));
        } catch (IOException e) {
            logger.severe("아바타 파일 삭제 실패: " + uuid + " (" + e.getMessage() + ")");
        }
    }
}
