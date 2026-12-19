package io.github.lumpq.darkforest.adapter;

import org.bukkit.Bukkit;

public final class PaperAdapters {
    private static volatile PaperAdapterRegistry current;

    private PaperAdapters() {}

    public static synchronized PaperAdapterRegistry initialize(ClassLoader classLoader) {
        current = PaperAdapterRegistry.load(Bukkit.getMinecraftVersion(), classLoader);
        return current;
    }

    public static PaperAdapterRegistry current() {
        PaperAdapterRegistry adapters = current;
        if (adapters == null) throw new IllegalStateException("Paper adapters have not been initialized");
        return adapters;
    }
}
