package io.github.lumpq.darkforest.mappings;

import java.util.Locale;

public enum ServerPlatform {
    PAPER("paper"),
    SPIGOT("spigot"),
    FOLIA("folia");

    private final String id;

    ServerPlatform(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ServerPlatform detect(String serverName, String serverClassName, String serverVersion,
                                        boolean hasFoliaSchedulers) {
        String identity = (value(serverName) + " " + value(serverClassName) + " " + value(serverVersion))
                .toLowerCase(Locale.ROOT);
        if (identity.contains("folia")) return FOLIA;
        if (identity.contains("paper") || identity.contains("purpur")) return PAPER;
        if (hasFoliaSchedulers) return FOLIA;
        return SPIGOT;
    }

    private static String value(String value) {
        return value == null ? "" : value;
    }
}
