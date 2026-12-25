package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.util.JsonFile;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/** 접속했던 플레이어의 이름입니다. 인증을 끄면 이 목록으로 가문 구성원을 찾습니다. */
public final class KnownPlayers {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    private static final class Data {
        Map<String, String> players = new TreeMap<>();
    }

    private final JsonFile<Data> file;
    private final PlatformBridge platform;
    private Data data = new Data();

    KnownPlayers(JavaPlugin plugin, PlatformBridge platform) {
        this.platform = platform;
        file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("info/players.json"), Data.class, Data::new, plugin.getLogger());
    }

    synchronized void load() {
        data = file.load();
        if (data.players == null) data.players = new TreeMap<>();
    }

    /** @return 이름이 바뀌었으면 이전 이름, 아니면 null */
    synchronized String remember(UUID id, String name) {
        String before = data.players.put(id.toString(), name);
        if (name.equals(before)) return null;
        file.save(data);
        return before;
    }

    synchronized Identity byUuid(UUID id) {
        String name = data.players.get(id.toString());
        return name == null ? null : new Identity(id, name, name);
    }

    synchronized Identity byName(String name) {
        return data.players.entrySet().stream().filter(entry -> entry.getValue().equalsIgnoreCase(name)).findFirst()
                .map(entry -> new Identity(UUID.fromString(entry.getKey()), entry.getValue(), entry.getValue())).orElse(null);
    }

    synchronized List<Identity> all() {
        return data.players.entrySet().stream().map(entry -> new Identity(UUID.fromString(entry.getKey()), entry.getValue(), entry.getValue())).toList();
    }

    /** 접속한 적이 없으면 Mojang에서 조회. 네트워크를 쓰므로 비동기 스레드에서 호출 */
    Identity find(String name) {
        Identity known = byName(name);
        if (known != null) return known;
        if (!NAME.matcher(name).matches()) return null;
        UUID id;
        String realName = name;
        if (Bukkit.getServer().getOnlineMode()) {
            PlatformBridge.Account account;
            try {
                account = platform.findAccount(name).join();
            } catch (RuntimeException e) {
                return null;
            }
            if (account == null) return null;
            id = account.id();
            realName = account.name();
        } else {
            id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        }
        remember(id, realName);
        return new Identity(id, realName, realName);
    }
}
