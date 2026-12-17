package io.github.lumpq.darkforest.mappings;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.ServiceLoader;

public final class PaperMappingRegistry {
    private final Map<String, PaperMappingAdapter> adapters;

    public PaperMappingRegistry(Iterable<? extends PaperMappingAdapter> adapters) {
        Map<String, PaperMappingAdapter> registered = new HashMap<>();
        for (PaperMappingAdapter adapter : adapters) {
            Objects.requireNonNull(adapter, "adapter");
            String version = Objects.requireNonNull(adapter.minecraftVersion(), "minecraftVersion");
            if (version.isBlank()) {
                throw new IllegalArgumentException("Minecraft version must not be blank");
            }
            if (registered.putIfAbsent(version, adapter) != null) {
                throw new IllegalArgumentException("Duplicate Paper mapping adapter for " + version);
            }
        }
        this.adapters = Map.copyOf(registered);
    }

    public static PaperMappingRegistry load(ClassLoader classLoader) {
        ClassLoader effectiveClassLoader = classLoader == null
                ? PaperMappingRegistry.class.getClassLoader()
                : classLoader;
        return new PaperMappingRegistry(ServiceLoader.load(PaperMappingAdapter.class, effectiveClassLoader));
    }

    public Optional<PaperMappingAdapter> resolve(String minecraftVersion) {
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        return Optional.ofNullable(adapters.get(minecraftVersion));
    }

    public Optional<NameTagMappingAdapter> resolveNameTagAdapter(String minecraftVersion) {
        return resolve(minecraftVersion).filter(NameTagMappingAdapter.class::isInstance)
                .map(NameTagMappingAdapter.class::cast);
    }
}
