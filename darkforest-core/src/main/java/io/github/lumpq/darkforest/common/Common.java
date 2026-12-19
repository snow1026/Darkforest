package io.github.lumpq.darkforest.common;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 강화(enhance) 와 랜덤 인챈트(enchant) 가 함께 쓰는 공용 도구 모음.
 * Darkforest#onEnable 에서 가장 먼저 init 을 호출합니다.
 */
public final class Common {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static Plugin plugin;

    private Common() {}

    public static void init(Plugin p) { plugin = p; }

    public static Plugin plugin() { return plugin; }

    /** 플러그인 네임스페이스의 키 (PDC 용) */
    public static NamespacedKey key(String name) { return new NamespacedKey(plugin, name); }

    /** MiniMessage 파싱 (기본적으로 기울임꼴 해제 - 아이템 이름/lore 용) */
    public static Component mm(String s, TagResolver... resolvers) {
        return MM.deserialize(s, resolvers).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** config.yml 의 debug: true 일 때만 콘솔에 출력 */
    public static void debug(String message) {
        if (plugin.getConfig().getBoolean("debug", false)) plugin.getLogger().info("[debug] " + message);
    }

    /** 파일이 없으면 jar 안의 기본 파일을 복사하고, 빠진 키는 jar 의 기본값으로 대체 */
    public static YamlConfiguration loadYaml(String path) {
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) plugin.saveResource(path, false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource(path)) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
        return yaml;
    }

    /** 숫자 표시: 정수면 소수점 없이, 아니면 소수 둘째 자리까지 */
    public static String fmt(double d) {
        return d == Math.floor(d) && !Double.isInfinite(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }
}
