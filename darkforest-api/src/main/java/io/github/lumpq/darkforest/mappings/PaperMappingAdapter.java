package io.github.lumpq.darkforest.mappings;

public interface PaperMappingAdapter extends PlatformMappingAdapter {
    @Override
    default String platform() {
        return ServerPlatform.PAPER.id();
    }
}
