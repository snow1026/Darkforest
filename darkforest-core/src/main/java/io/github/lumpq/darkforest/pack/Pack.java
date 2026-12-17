package io.github.lumpq.darkforest.pack;

import io.github.lumpq.darkforest.pack.GlyphRegistry.Glyph;
import io.github.lumpq.darkforest.pack.type.GlyphType;
import io.github.lumpq.darkforest.pack.type.ItemModelType;
import io.github.lumpq.darkforest.pack.type.RawType;
import io.github.lumpq.darkforest.pack.type.SoundType;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 리소스팩 시스템의 입구 (force 와 무관하게 플러그인 어디서든 사용).
 * <p>
 *   plugins/Darkforest/pack.yml            설정
 *   plugins/Darkforest/pack/<폴더>/...      원본 에셋. 폴더 이름 = 종류(type), 안의 경로 = path
 *       ui/force/classic.png               Pack.background("ui", "force/classic", 0)   GUI 배경 글리프
 *       icon/force/star.png                Pack.glyphText("icon", "force/star")        글자 속 아이콘
 *       item/force/enhance_stone.png|json  Pack.itemModel("force/enhance_stone")       아이템 모델
 *       sound/force/success.ogg            사운드 "<namespace>:force.success"
 *       raw/assets/...                     zip 에 그대로 복사
 *   plugins/Darkforest/pack/build/Darkforest-pack.zip   결과물
 */
@SuppressWarnings("PatternValidation")
public final class Pack {
    private static Plugin plugin;
    private static PackConfig config;
    private static GlyphRegistry registry;
    private static PackBuilder.Result last;
    private static final Map<String, PackType> TYPES = new LinkedHashMap<>();
    private static final PackServer SERVER = new PackServer();
    private static final Set<UUID> LOADED = ConcurrentHashMap.newKeySet();
    private static final Set<String> WARNED = new HashSet<>();

    private Pack() {}

    // ------------------------------------------------------------ 시작 / 종료
    public static void init(Plugin p) {
        plugin = p;
        registerType(new GlyphType("ui", 0, 13));
        registerType(new GlyphType("icon", 9, 8));
        registerType(new ItemModelType());
        registerType(new SoundType());
        registerType(new RawType());
        reload(true);
    }

    public static void shutdown() { SERVER.stop(); }

    /** 새 변환기 등록. pack.yml 의 types 에 "폴더: 변환기id" 를 적으면 그 폴더가 이 변환기로 처리됩니다. */
    public static void registerType(PackType type) { TYPES.put(type.id(), type); }

    /**
     * pack.yml 과 pack/ 폴더를 다시 읽고 필요하면 팩을 다시 만듭니다.
     * startup=true 면 build.on-start, 아니면 build.on-reload 설정을 따릅니다.
     */
    public static synchronized void reload(boolean startup) {
        config = PackConfig.load(loadYaml(), plugin.getLogger());
        Path dir = dir();
        createFolders(dir);
        registry = new GlyphRegistry(new File(dir.toFile(), "registry.yml"), config.glyphStart);
        registry.load();
        SERVER.stop();
        if (!config.enabled) return;

        if (startup ? config.buildOnStart : config.buildOnReload) build();
        if (config.host.enabled()) startHost();
    }

    /** 지금 팩을 다시 만든다. 실패하면 null */
    public static synchronized PackBuilder.Result build() {
        if (config == null || !config.enabled) return null;
        try {
            PackBuilder.Result r = new PackBuilder(TYPES).build(config, dir(), registry, zipPath(),
                    plugin.getDataFolder().toPath(), plugin.getLogger());
            last = r;
            for (String w : r.warnings()) plugin.getLogger().warning("[pack] " + w);
            plugin.getLogger().info("[pack] 리소스팩 빌드 완료: 파일 " + r.files() + "개, 글리프 " + r.glyphs()
                    + "개, " + r.millis() + "ms (sha1 " + r.sha1().substring(0, 8) + ")");
            if (config.send.enabled() && config.send.resendOnBuild()) {
                PlatformScheduler.runGlobal(plugin, () -> Bukkit.getOnlinePlayers().forEach(player ->
                        PlatformScheduler.runEntity(player, () -> send(player))));
            }
            return r;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("[pack] 리소스팩 빌드 실패: " + e);
            return null;
        }
    }

    // ------------------------------------------------------------ 조회
    public static boolean enabled() { return config != null && config.enabled; }

    public static PackConfig config() { return config; }

    public static PackBuilder.Result lastBuild() { return last; }

    public static Collection<Glyph> glyphs() {
        return registry == null ? List.of() : registry.all();
    }

    public static Path dir() { return plugin.getDataFolder().toPath().resolve("pack"); }

    public static Path zipPath() { return dir().resolve(config.output); }

    /** 글리프를 쓰는 글꼴 (Component#font 에 사용) */
    public static Key font() { return Key.key(config.namespace, config.font); }

    /** 팩에 등록된 글리프 (type = pack 폴더 이름, path = 확장자 없는 경로). 없으면 null */
    public static Glyph glyph(String type, String path) {
        return registry == null ? null : registry.get(type + "/" + clean(path));
    }

    /** 글자 속에 넣는 글리프(아이콘 등). 에셋이 없으면 null */
    public static Component glyphText(String type, String path) {
        Glyph g = glyph(type, path);
        if (g == null) {
            warnOnce("glyph:" + type + "/" + path, "글리프를 찾을 수 없습니다: " + type + "/" + clean(path)
                    + " (pack/" + type + "/" + clean(path) + ".png 가 있는지, /darkforest pack build 를 했는지 확인하세요)");
            return null;
        }
        return Component.text(g.text()).font(font()).color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    /**
     * 인벤토리 제목 앞에 붙이는 배경 이미지. 반환값 뒤에 제목 텍스트를 이어 붙이면 됩니다.
     * 글리프를 컨테이너 왼쪽 끝(+xOffset)에 그린 뒤, 제목 글자가 원래 위치(8px)에서 시작하도록 되돌립니다.
     * 에셋이 없으면 null (일반 제목을 쓰면 됨)
     */
    public static Component background(String type, String path, int xOffset) {
        Glyph g = glyph(type, path);
        if (g == null) {
            warnOnce("bg:" + type + "/" + path, "GUI 배경을 찾을 수 없어 기본 제목을 사용합니다: " + type + "/" + clean(path)
                    + " (pack/" + type + "/" + clean(path) + ".png 를 넣고 /darkforest pack build)");
            return null;
        }
        String text = SpaceFont.shift(xOffset - 8) + g.text() + SpaceFont.shift(8 - xOffset - g.advance());
        return Component.text(text).font(font()).color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    /**
     * 아이템 모델 키 "<namespace>:<경로>" (ItemMeta#setItemModel 에 사용).
     * type 은 item 변환기에 연결된 pack 폴더 이름. 팩이 꺼져 있거나 종류가 맞지 않으면 null
     */
    public static NamespacedKey itemModel(String type, String path) {
        if (!enabled()) return null;
        if (!"item".equals(config.types.get(type))) {
            warnOnce("itemtype:" + type, "'" + type + "' 폴더는 item 변환기에 연결되어 있지 않습니다. (pack.yml types)");
            return null;
        }
        return NamespacedKey.fromString(config.namespace + ":" + clean(path));
    }

    public static NamespacedKey itemModel(String path) { return itemModel("item", path); }

    /** "/force\\classic.png" -> "force/classic" */
    public static String clean(String path) {
        String p = path.trim().replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        String lower = p.toLowerCase(Locale.ROOT);
        for (String ext : List.of(".png", ".json", ".ogg")) {
            if (lower.endsWith(ext)) return p.substring(0, p.length() - ext.length());
        }
        return p;
    }

    // ------------------------------------------------------------ 배포
    public static UUID packId() {
        return UUID.nameUUIDFromBytes(("darkforest-pack:" + config.namespace).getBytes(StandardCharsets.UTF_8));
    }

    /** 이 플레이어가 우리 리소스팩을 적용했는지. 팩 전송(send)을 쓰지 않으면 상태를 알 수 없으므로 true 로 간주 */
    public static boolean doesNotHavePack(Player p) {
        return config.send.enabled() && !LOADED.contains(p.getUniqueId());
    }

    static void markLoaded(UUID id, boolean loaded) {
        if (loaded) LOADED.add(id); else LOADED.remove(id);
    }

    /** 팩을 플레이어에게 보낸다. 팩이 없거나 URL 이 없으면 false */
    public static boolean send(Player p) {
        String url = url();
        Path zip = config.enabled ? zipPath() : null;
        if (url == null || url.isBlank() || zip == null || !Files.isRegularFile(zip)) return false;
        try {
            byte[] hash = hexToBytes(PackBuilder.sha1(zip));
            Component prompt = config.send.prompt().isBlank() ? null
                    : MiniMessage.miniMessage().deserialize(config.send.prompt());
            p.setResourcePack(packId(), url, hash, prompt == null ? null : PlatformText.legacy(prompt), config.send.required());
            return true;
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("[pack] 리소스팩 전송 실패: " + e);
            return false;
        }
    }

    /** 플레이어가 내려받을 URL (host 사용 시 public-url, 아니면 send.url) */
    public static String url() {
        if (config.host.enabled()) {
            String u = config.host.publicUrl();
            if (u == null || u.isBlank()) {
                String ip = Bukkit.getIp();
                u = "https://" + (ip.isBlank() ? "localhost" : ip) + ":" + config.host.port()
                        + "/" + zipPath().getFileName();
                warnOnce("host-url", "host.public-url 이 비어 있어 " + u + " 를 사용합니다. 플레이어가 실제로 접속할 수 있는 주소로 설정하세요.");
            }
            return u;
        }
        return config.send.url();
    }

    private static void startHost() {
        PackConfig.Host h = config.host;
        try {
            SERVER.start(h.bind(), h.port(), Pack::zipPath);
            plugin.getLogger().info("[pack] 리소스팩 호스팅 시작: " + h.bind() + ":" + h.port());
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("[pack] 리소스팩 호스팅을 시작하지 못했습니다: " + e);
        }
    }

    // ------------------------------------------------------------ 내부
    private static void createFolders(Path dir) {
        try {
            for (String folder : config.types.keySet()) Files.createDirectories(dir.resolve(folder));
            Files.createDirectories(dir.resolve("ui/force"));
            Files.createDirectories(dir.resolve("item/force"));
        } catch (IOException e) {
            plugin.getLogger().warning("[pack] pack 폴더를 만들지 못했습니다: " + e.getMessage());
        }
    }

    private static YamlConfiguration loadYaml() {
        File file = new File(plugin.getDataFolder(), "pack.yml");
        if (!file.exists()) plugin.saveResource("pack.yml", false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource("pack.yml")) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
        return yaml;
    }

    private static byte[] hexToBytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

    static void warnOnce(String key, String message) {
        if (WARNED.add(key)) plugin.getLogger().warning("[pack] " + message);
    }
}
