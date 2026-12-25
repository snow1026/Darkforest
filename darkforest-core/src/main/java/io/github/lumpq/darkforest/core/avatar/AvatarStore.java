package io.github.lumpq.darkforest.core.avatar;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/** plugins/Darkforest/info/avatars/<uuid>.json */
public final class AvatarStore {
    public record Snapshot(String uuid, String name, String json) {}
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
        File[] files = dir.toFile().listFiles((directory, name) -> name.endsWith(".json"));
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
                        data.stacks[i] = DarkforestImpl.get().platform().deserialize(Base64.getDecoder().decode(data.items[i]));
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
        return write(prepare(data), true);
    }

    /** Bukkit 아이템 데이터를 호출 스레드에서 복제·직렬화해 안전한 비동기 저장 스냅샷을 만듭니다. */
    public Snapshot prepare(AvatarData data) {
        AvatarData snapshot = data.copy();
        snapshot.items = new String[AvatarData.SIZE];
        for (int i = 0; i < AvatarData.SIZE; i++) {
            ItemStack item = snapshot.stacks[i];
            if (!ItemUtil.isEmpty(item)) {
                snapshot.items[i] = Base64.getEncoder().encodeToString(DarkforestImpl.get().platform().serialize(item));
            }
        }
        return new Snapshot(snapshot.uuid, snapshot.name, gson.toJson(snapshot));
    }

    /** 디스크 기록. 이동 저장은 sync=false, 퇴장·종료 저장은 sync=true 를 사용합니다. */
    public synchronized boolean write(Snapshot snapshot, boolean sync) {
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(snapshot.uuid() + ".json");
            Path temp = dir.resolve(snapshot.uuid() + ".tmp");
            try (FileOutputStream stream = new FileOutputStream(temp.toFile())) {
                stream.write(snapshot.json().getBytes(StandardCharsets.UTF_8));
                if (sync) stream.getFD().sync();
            }
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            logger.severe("아바타 저장 실패 (" + snapshot.name() + "): " + e.getMessage());
            return false;
        }
    }

    public synchronized void delete(UUID uuid) {
        try {
            Files.deleteIfExists(dir.resolve(uuid + ".json"));
        } catch (IOException e) {
            logger.severe("아바타 파일 삭제 실패: " + uuid + " (" + e.getMessage() + ")");
        }
    }
}
