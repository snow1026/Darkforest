package io.github.lumpq.darkforest.mappings.pack;

import io.github.lumpq.darkforest.pack.adapter.PackFormatAdapter;

public abstract class PaperPackFormatAdapter implements PackFormatAdapter {
    private final String version;
    private final Format minimum;

    protected PaperPackFormatAdapter(String version) {
        this.version = java.util.Objects.requireNonNull(version, "version");
        this.minimum = switch (version) {
            case "1.21.9", "1.21.10" -> new Format(69, null);
            case "1.21.11" -> new Format(75, null);
            case "26.1.1", "26.1.2" -> new Format(84, null);
            case "26.2" -> new Format(88, null);
            case "26.3" -> new Format(97, 1);
            case "26.4" -> new Format(104, null);
            default -> throw new IllegalStateException("No resource-pack format mapping for Minecraft " + version);
        };
        this.maximum = new Format(minimum.major(), null);
    }

    private final Format maximum;

    @Override public String minecraftVersion() { return version; }
    @Override public Format minimumSupportedPackFormat() { return minimum; }
    @Override public Format maximumSupportedPackFormat() { return maximum; }
    @Override public boolean modernMetadata() { return true; }
}
