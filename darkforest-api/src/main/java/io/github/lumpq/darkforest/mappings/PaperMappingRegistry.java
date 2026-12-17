package io.github.lumpq.darkforest.mappings;

import java.util.*;

public final class PaperMappingRegistry {
    private final Map<Key, PlatformMappingAdapter> adapters;

    public PaperMappingRegistry(Iterable<? extends PlatformMappingAdapter> adapters) {
        Map<Key, PlatformMappingAdapter> registered = new HashMap<>();
        for (PlatformMappingAdapter adapter : adapters) {
            Objects.requireNonNull(adapter, "adapter");
            String version = Objects.requireNonNull(adapter.minecraftVersion(), "minecraftVersion");
            if (version.isBlank()) {
                throw new IllegalArgumentException("Minecraft version must not be blank");
            }
            String platform = Objects.requireNonNull(adapter.platform(), "platform").toLowerCase(Locale.ROOT);
            if (platform.isBlank()) {
                throw new IllegalArgumentException("Platform must not be blank");
            }
            Key key = new Key(platform, version);
            if (registered.putIfAbsent(key, adapter) != null) {
                throw new IllegalArgumentException("Duplicate mapping adapter for " + platform + " " + version);
            }
        }
        this.adapters = Map.copyOf(registered);
    }

    public static PaperMappingRegistry load(ClassLoader classLoader) {
        ClassLoader effectiveClassLoader = classLoader == null
                ? PaperMappingRegistry.class.getClassLoader()
                : classLoader;
        return new PaperMappingRegistry(ServiceLoader.load(PlatformMappingAdapter.class, effectiveClassLoader));
    }

    public Optional<PaperMappingAdapter> resolve(String minecraftVersion) {
        return resolve(ServerPlatform.PAPER.id(), minecraftVersion)
                .filter(PaperMappingAdapter.class::isInstance)
                .map(PaperMappingAdapter.class::cast);
    }

    public Optional<PlatformMappingAdapter> resolve(String platform, String minecraftVersion) {
        Objects.requireNonNull(platform, "platform");
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        return Optional.ofNullable(adapters.get(new Key(platform.toLowerCase(Locale.ROOT), minecraftVersion)));
    }

    public Optional<NameTagMappingAdapter> resolveNameTagAdapter(String minecraftVersion) {
        return resolve(minecraftVersion).filter(NameTagMappingAdapter.class::isInstance)
                .map(NameTagMappingAdapter.class::cast);
    }

    public Optional<NameTagMappingAdapter> resolveNameTagAdapter(String platform, String minecraftVersion) {
        return resolve(platform, minecraftVersion).filter(NameTagMappingAdapter.class::isInstance)
                .map(NameTagMappingAdapter.class::cast);
    }

    public int size() {
        return adapters.size();
    }

    private record Key(String platform, String minecraftVersion) {}
}
