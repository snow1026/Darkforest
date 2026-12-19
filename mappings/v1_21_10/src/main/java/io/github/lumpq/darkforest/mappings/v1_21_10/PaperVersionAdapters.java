package io.github.lumpq.darkforest.mappings.v1_21_10;

@SuppressWarnings("unused")
public final class PaperVersionAdapters {
    private PaperVersionAdapters() {}

    public static final class PaperEnchantAdapter
            extends io.github.lumpq.darkforest.mappings.enchant.PaperEnchantAdapter {
        public PaperEnchantAdapter() { super("1.21.10"); }
    }

    public static final class PaperRegistryAdapter
            extends io.github.lumpq.darkforest.mappings.registry.PaperRegistryAdapter {
        public PaperRegistryAdapter() { super("1.21.10"); }
    }

    public static final class PaperItemAdapter extends io.github.lumpq.darkforest.mappings.item.PaperItemAdapter {
        public PaperItemAdapter() { super("1.21.10"); }
    }

    public static final class PaperAvatarAdapter extends io.github.lumpq.darkforest.mappings.avatar.PaperAvatarAdapter {
        public PaperAvatarAdapter() { super("1.21.10"); }
    }

    public static final class PaperTextAdapter extends io.github.lumpq.darkforest.mappings.text.PaperTextAdapter {
        public PaperTextAdapter() { super("1.21.10"); }
    }

    public static final class PaperAttributeAdapter
            extends io.github.lumpq.darkforest.mappings.attribute.PaperAttributeAdapter {
        public PaperAttributeAdapter() { super("1.21.10"); }
    }

    public static final class PaperPackFormatAdapter extends io.github.lumpq.darkforest.mappings.pack.PaperPackFormatAdapter {
        public PaperPackFormatAdapter() { super("1.21.10"); }
    }
}
