package io.github.lumpq.darkforest.core.auth;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.logging.Logger;

/**
 * 등록 정보 저장소.
 *  plugins/Darkforest/info/user/<uuid>.json      : 등록된 사용자 1명당 파일 1개
 *  plugins/Darkforest/info/state.json            : 차단 목록, 삭제 기록, 등록 정지 여부
 */
public final class AuthStore {
    private static final class State {
        boolean registrationOpen = true;
        List<AuthUser> blocked = new ArrayList<>();
        Map<String, AuthUser> deleted = new LinkedHashMap<>();
    }

    private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private final Path usersDir;
    private final Path stateFile;
    private final Logger logger;
    private final Map<String, AuthUser> users = new LinkedHashMap<>();   // 키: userName 소문자
    private final Map<UUID, AuthUser> usersByUuid = new HashMap<>();
    private State state = new State();
    private boolean broken;

    public AuthStore(File dataFolder, Logger logger) {
        this.usersDir = dataFolder.toPath().resolve("info").resolve("user");
        this.stateFile = dataFolder.toPath().resolve("info").resolve("state.json");
        this.logger = logger;
    }

    public synchronized void load() {
        users.clear();
        usersByUuid.clear();
        state = new State();
        broken = false;
        try {
            Files.createDirectories(usersDir);
            if (Files.exists(stateFile)) {
                State read = gson.fromJson(Files.readString(stateFile, StandardCharsets.UTF_8), State.class);
                if (read != null) state = read;
                if (state.blocked == null) state.blocked = new ArrayList<>();
                if (state.deleted == null) state.deleted = new LinkedHashMap<>();
            }
        } catch (Exception e) {
            broken = true;   // 차단 목록을 덮어써서 잃지 않도록 변경을 막음
            logger.severe("info/state.json 을 읽지 못해 등록 변경을 막습니다: " + e.getMessage());
        }
        File[] files = usersDir.toFile().listFiles((directory, name) -> name.endsWith(".json"));
        if (files == null) return;
        for (File file : files) {
            try {
                AuthUser user = gson.fromJson(Files.readString(file.toPath(), StandardCharsets.UTF_8), AuthUser.class);
                if (user == null || user.userName() == null || user.uuid() == null) {
                    logger.warning("잘못된 등록 파일: " + file.getName());
                    continue;
                }
                user.uniqueId();   // 형식 검사
                AuthUser replaced = users.put(key(user.userName()), user);
                if (replaced != null) usersByUuid.remove(replaced.uniqueId(), replaced);
                usersByUuid.put(user.uniqueId(), user);
            } catch (Exception e) {
                logger.warning("등록 파일을 읽지 못했습니다 (" + file.getName() + "): " + e.getMessage());
            }
        }
    }

    public synchronized AuthUser byName(String userName) {
        return users.get(key(userName));
    }

    public synchronized AuthUser byUuid(UUID uuid) {
        return usersByUuid.get(uuid);
    }

    public synchronized AuthUser byMinecraftName(String minecraftName) {
        for (AuthUser user : users.values()) {
            if (user.minecraftName().equalsIgnoreCase(minecraftName)) return user;
        }
        return null;
    }

    public synchronized long countByDiscord(String discordId) {
        if (discordId == null || discordId.isEmpty()) return 0;
        return users.values().stream().filter(u -> discordId.equals(u.discordId())).count();
    }

    public synchronized boolean minecraftNameTaken(String name) {
        return users.values().stream().anyMatch(u -> u.minecraftName().equalsIgnoreCase(name));
    }

    public synchronized List<AuthUser> all() {
        return new ArrayList<>(users.values());
    }

    public synchronized List<String> blockedNames() {
        return state.blocked.stream().map(AuthUser::userName).toList();
    }

    public synchronized boolean isBlocked(String discordId, String uuid, String minecraftName, String userName) {
        for (AuthUser b : state.blocked) {
            if (discordId != null && !discordId.isEmpty() && discordId.equals(b.discordId())) return true;
            if (uuid != null && !uuid.isEmpty() && uuid.equals(b.uuid())) return true;
            if (minecraftName != null && minecraftName.equalsIgnoreCase(b.minecraftName())) return true;
            if (userName != null && userName.equalsIgnoreCase(b.userName())) return true;
        }
        return false;
    }

    public synchronized boolean registrationOpen() {
        return state.registrationOpen;
    }

    public synchronized void setRegistrationOpen(boolean open) throws IOException {
        checkWritable();
        state.registrationOpen = open;
        saveState();
    }

    public synchronized void save(AuthUser user) throws IOException {
        checkWritable();
        user.uniqueId();
        write(userPath(user), gson.toJson(user));
        AuthUser replaced = users.put(key(user.userName()), user);
        if (replaced != null) usersByUuid.remove(replaced.uniqueId(), replaced);
        usersByUuid.put(user.uniqueId(), user);
    }

    /** 삭제한 정보를 반환. 없으면 null */
    public synchronized AuthUser delete(String userName) throws IOException {
        checkWritable();
        AuthUser user = users.get(key(userName));
        if (user == null) return null;
        state.deleted.put(key(userName), user);
        saveState();
        Files.deleteIfExists(userPath(user));
        users.remove(key(userName));
        usersByUuid.remove(user.uniqueId(), user);
        return user;
    }

    public synchronized void recordEvaluation(UUID targetUuid, UUID evaluatorUuid, String sessionId, String criterion, int score) throws IOException {
        checkWritable();
        if (targetUuid.equals(evaluatorUuid)) throw new IllegalArgumentException("자기 자신은 평가할 수 없습니다.");
        if (sessionId == null || sessionId.isBlank()) throw new IllegalArgumentException("평가 세션이 올바르지 않습니다.");
        if (criterion == null || !criterion.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("평가 항목이 올바르지 않습니다.");
        if (score < 1 || score > 5) throw new IllegalArgumentException("점수는 1~5점만 입력할 수 있습니다.");
        if (byUuid(evaluatorUuid) == null) throw new IllegalArgumentException("평가자가 인증 사용자로 등록되어 있지 않습니다.");
        AuthUser target = byUuid(targetUuid);
        if (target == null) throw new IllegalArgumentException("평가 대상이 인증 사용자로 등록되어 있지 않습니다.");
        AuthUser updated = target.withEvaluation(sessionId, evaluatorUuid.toString(), criterion, score,
                OffsetDateTime.now().toString());
        save(updated);
    }

    public synchronized boolean removeEvaluationSession(String sessionId) throws IOException {
        checkWritable();
        boolean removed = false;
        for (AuthUser user : new ArrayList<>(users.values())) {
            AuthUser updated = user.withoutEvaluationSession(sessionId);
            if (updated != user) {
                save(updated);
                removed = true;
            }
        }
        return removed;
    }

    /** 현재 등록자 또는 삭제 기록을 차단. 기록이 없으면 이름만 차단합니다. */
    public synchronized void block(String userName) throws IOException {
        checkWritable();
        AuthUser user = users.get(key(userName));
        if (user == null) user = state.deleted.get(key(userName));
        if (user == null) user = new AuthUser("", userName, userName, "", "", null, "", "");
        state.blocked.removeIf(b -> b.userName().equalsIgnoreCase(userName));
        state.blocked.add(user);
        saveState();
    }

    public synchronized boolean unblock(String userName) throws IOException {
        checkWritable();
        boolean removed = state.blocked.removeIf(b -> b.userName().equalsIgnoreCase(userName));
        if (removed) saveState();
        return removed;
    }

    private void checkWritable() throws IOException {
        if (broken) throw new IOException("info/state.json 이 손상되었습니다. 파일을 고친 뒤 리로드하세요.");
    }

    private void saveState() throws IOException {
        write(stateFile, gson.toJson(state));
    }

    private Path userPath(AuthUser user) {
        return usersDir.resolve(user.uniqueId() + ".json");
    }

    private static void write(Path path, String text) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String key(String userName) {
        return userName.toLowerCase(Locale.ROOT);
    }
}
