package io.github.lumpq.darkforest.core.pack;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.version.pack.PackFormat;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;
import java.util.logging.Logger;

/** pack.yml 을 읽은 결과 (불변). */
public final class PackConfig {

    public record Send(boolean enabled, boolean required, String prompt, String url, int delayTicks, boolean resendOnBuild) {}

    public record Host(boolean enabled, String bind, int port, String publicUrl, int maxPackSizeMb) {}

    /** 에셋별 옵션(assets."<폴더>/<경로>") 위에 변환기 기본 옵션(defaults.<변환기>)을 겹쳐 읽는 도우미 */
    public static final class Options {
        private final ConfigurationSection asset;
        private final ConfigurationSection def;

        Options(ConfigurationSection asset, ConfigurationSection def) {
            this.asset = asset;
            this.def = def;
        }

        private ConfigurationSection pick(String key) {
            if (asset != null && asset.contains(key)) return asset;
            if (def != null && def.contains(key)) return def;
            return null;
        }

        public int getInt(String key, int fallback) {
            ConfigurationSection s = pick(key);
            return s != null ? s.getInt(key) : fallback;
        }

        public double getDouble(String key, double fallback) {
            ConfigurationSection s = pick(key);
            return s != null ? s.getDouble(key) : fallback;
        }

        public boolean getBoolean(String key, boolean fallback) {
            ConfigurationSection s = pick(key);
            return s != null ? s.getBoolean(key) : fallback;
        }

        public String getString(String key, String fallback) {
            ConfigurationSection s = pick(key);
            return s != null ? s.getString(key, fallback) : fallback;
        }
    }

    public final boolean enabled;
    public final String namespace;
    public final String font;
    public final String description;
    public final PackFormat minFormat;
    public final PackFormat maxFormat;
    public final boolean mcmetaModern;
    public final int glyphStart;
    public final boolean rewriteTextures;
    /** 폴더 이름 -> 변환기 id */
    public final Map<String, String> types;
    public final boolean buildOnStart;
    public final boolean buildOnReload;
    public final boolean compress;
    public final String output;
    public final List<String> extraDirs;
    public final Send send;
    public final Host host;
    private final ConfigurationSection defaults;
    private final ConfigurationSection assets;

    private PackConfig(YamlConfiguration y, Logger log) {
        enabled = y.getBoolean("enabled", true);
        namespace = y.getString("namespace", "darkforest").toLowerCase(Locale.ROOT).trim();
        font = y.getString("font", "main").toLowerCase(Locale.ROOT).trim();
        description = y.getString("description", "Darkforest");

        ConfigurationSection mc = sec(y, "mcmeta");
        var formatBridge = DarkforestImpl.get().bridge().packFormat();
        minFormat = format(mc, "min-format", formatBridge.minimum());
        maxFormat = format(mc, "max-format", formatBridge.maximum());
        mcmetaModern = mc.getBoolean("modern", true);

        int start = 0xE000;
        try {
            start = Integer.parseInt(y.getString("glyph-start", "E000").trim().replace("0x", ""), 16);
        } catch (NumberFormatException e) {
            log.warning("[pack.yml] glyph-start 는 16진수여야 합니다. E000 을 사용합니다.");
        }
        glyphStart = Math.clamp(start, 0xE000, 0xF7FF);
        rewriteTextures = y.getBoolean("rewrite-textures", true);

        Map<String, String> t = new LinkedHashMap<>();
        ConfigurationSection ts = sec(y, "types");
        for (String folder : ts.getKeys(false)) t.put(folder, ts.getString(folder, folder).toLowerCase(Locale.ROOT));
        if (t.isEmpty()) {
            for (String d : List.of("ui", "icon", "item", "sound", "raw")) t.put(d, d);
        }
        types = Collections.unmodifiableMap(t);

        ConfigurationSection b = sec(y, "build");
        buildOnStart = b.getBoolean("on-start", true);
        buildOnReload = b.getBoolean("on-reload", true);
        compress = b.getBoolean("compress", true);
        output = b.getString("output", "build/Darkforest-pack.zip");
        extraDirs = List.copyOf(b.getStringList("extra-dirs"));

        ConfigurationSection s = sec(y, "send");
        send = new Send(s.getBoolean("enabled", false), s.getBoolean("required", false),
                s.getString("prompt", ""), s.getString("url", ""),
                Math.max(0, s.getInt("delay-ticks", 20)), s.getBoolean("resend-on-build", true));
        ConfigurationSection h = sec(y, "host");
        host = new Host(h.getBoolean("enabled", false), h.getString("bind", "0.0.0.0"),
                h.getInt("port", 8765), h.getString("public-url", ""),
                Math.clamp(h.getInt("max-pack-size-mb", 512), 1, 2048));

        defaults = sec(y, "defaults");
        assets = sec(y, "assets");
    }

    public static PackConfig load(YamlConfiguration y, Logger log) { return new PackConfig(y, log); }

    private static PackFormat format(ConfigurationSection section, String key, PackFormat fallback) {
        if (section.getDouble(key) <= 0) return fallback;
        return PackFormat.fromNumber(section.getDouble(key));
    }

    /** handler: 변환기 id, folder: 폴더 이름, path: 확장자를 뺀 상대 경로 (예: ui/classic) */
    public Options options(String handler, String folder, String path) {
        return new Options(assets.getConfigurationSection(folder + "/" + path), defaults.getConfigurationSection(handler));
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }
}
