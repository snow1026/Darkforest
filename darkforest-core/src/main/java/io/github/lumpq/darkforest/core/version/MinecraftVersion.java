package io.github.lumpq.darkforest.core.version;

import org.bukkit.Bukkit;

import java.util.regex.Pattern;

/** 비교할 수 있는 Minecraft 버전입니다. */
public record MinecraftVersion(int major, int minor, int patch) implements Comparable<MinecraftVersion> {
    private static final Pattern FORMAT = Pattern.compile("\\d{1,9}(\\.\\d{1,9}){1,2}");

    public static MinecraftVersion current() {
        return parse(Bukkit.getMinecraftVersion());
    }

    public static MinecraftVersion parse(String value) {
        if (value == null || !FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Minecraft 버전 형식이 아닙니다: " + value);
        }
        String[] parts = value.split("\\.");
        return new MinecraftVersion(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                parts.length > 2 ? Integer.parseInt(parts[2]) : 0);
    }

    /** 1.21.x, 26.1.x처럼 앞 두 자리가 같은 버전인지 */
    public boolean sameLine(MinecraftVersion other) {
        return major == other.major && minor == other.minor;
    }

    @Override
    public int compareTo(MinecraftVersion other) {
        if (major != other.major) return Integer.compare(major, other.major);
        if (minor != other.minor) return Integer.compare(minor, other.minor);
        return Integer.compare(patch, other.patch);
    }

    @Override
    public String toString() {
        return major + "." + minor + (patch == 0 ? "" : "." + patch);
    }
}
