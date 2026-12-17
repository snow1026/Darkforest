package io.github.lumpq.darkforest.platform;

import java.util.ServiceLoader;

public final class PlatformAdapters {
    private static final PlatformAdapter ADAPTER = load();

    private PlatformAdapters() {}

    public static PlatformAdapter current() {
        return ADAPTER;
    }

    private static PlatformAdapter load() {
        for (PlatformAdapter adapter : ServiceLoader.load(
                PlatformAdapter.class, PlatformAdapters.class.getClassLoader())) {
            if (adapter.supports()) return adapter;
        }
        return new BukkitPlatformAdapter();
    }
}
