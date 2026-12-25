package io.github.lumpq.darkforest.core.text;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.util.Keys;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;

/**
 * 게임이 제공하는 이름을 표시합니다. Paper와 Folia에서는 번역 키를 보내 플레이어의 언어로 표시하고,
 * 번역 키를 쓸 수 없는 Spigot에서는 {@code darkforest-names.properties}의 한국어 이름을 사용합니다.
 */
public final class Names {
    private static final Properties KOREAN = load();

    private Names() {}

    public static String enchantment(Enchantment enchantment) {
        NamespacedKey key = Keys.of(enchantment);
        return translate("enchantment." + key.getNamespace() + "." + key.getKey());
    }

    public static String enchantmentLevel(int level) {
        return level >= 1 && level <= 10 ? translate("enchantment.level." + level) : String.valueOf(level);
    }

    /** @param id speed 같은 포션 효과 이름 */
    public static String effect(String id) { return translate("effect.minecraft." + id); }

    public static String material(Material material) {
        NamespacedKey key = Keys.of(material);
        String path = key.getNamespace() + "." + key.getKey();
        return translate((material.isBlock() ? "block." : "item.") + path);
    }

    /** args는 MiniMessage. 번역문의 %s 자리에 순서대로 들어감 */
    public static String translate(String key, String... args) {
        return DarkforestImpl.get().platform().translate(key, fallback(key), args);
    }

    /** 번역 키를 쓸 수 없는 곳(Discord 등)에서 쓰는 한국어 이름. 이름이 없으면 ID를 읽기 쉽게 바꿈 */
    public static String korean(Material material) {
        String id = material.name().toLowerCase(Locale.ROOT);
        for (String kind : new String[]{"item.minecraft.", "block.minecraft."}) if (KOREAN.containsKey(kind + id)) return KOREAN.getProperty(kind + id);
        return fallback(id);
    }

    public static String korean(String key) { return fallback(key); }

    static String fallback(String key) {
        String korean = KOREAN.getProperty(key);
        if (korean != null) return korean;
        StringBuilder out = new StringBuilder();
        for (String word : key.substring(key.lastIndexOf('.') + 1).split("[_/]")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return out.toString();
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream in = Names.class.getClassLoader().getResourceAsStream("darkforest-names.properties")) {
            if (in != null) properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException ignored) { }
        return properties;
    }
}
