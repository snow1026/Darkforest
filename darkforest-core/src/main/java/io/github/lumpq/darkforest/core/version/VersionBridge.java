package io.github.lumpq.darkforest.core.version;

import io.github.lumpq.darkforest.core.version.attribute.AttributeBridge;
import io.github.lumpq.darkforest.core.version.avatar.AvatarBridge;
import io.github.lumpq.darkforest.core.version.enchant.EnchantBridge;
import io.github.lumpq.darkforest.core.version.item.ItemBridge;
import io.github.lumpq.darkforest.core.version.nametag.NameTagBridge;
import io.github.lumpq.darkforest.core.version.pack.PackFormatBridge;
import io.github.lumpq.darkforest.core.version.registry.RegistryBridge;
import io.github.lumpq.darkforest.core.version.text.TextBridge;

import java.util.Objects;

/** 서버 버전에 맞게 선택된 구현 묶음입니다. */
public record VersionBridge(String id, AttributeBridge attributes, AvatarBridge avatars, EnchantBridge enchants,
                            ItemBridge items, NameTagBridge nameTags, PackFormatBridge packFormat,
                            RegistryBridge registries, TextBridge text) {
    public VersionBridge {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(attributes, "attributes");
        Objects.requireNonNull(avatars, "avatars");
        Objects.requireNonNull(enchants, "enchants");
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(nameTags, "nameTags");
        Objects.requireNonNull(packFormat, "packFormat");
        Objects.requireNonNull(registries, "registries");
        Objects.requireNonNull(text, "text");
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public static final class Builder {
        private final String id;
        private AttributeBridge attributes;
        private AvatarBridge avatars;
        private EnchantBridge enchants;
        private ItemBridge items;
        private NameTagBridge nameTags;
        private PackFormatBridge packFormat;
        private RegistryBridge registries;
        private TextBridge text;

        private Builder(String id) {
            this.id = id;
        }

        public Builder attributes(AttributeBridge value) { attributes = value; return this; }
        public Builder avatars(AvatarBridge value) { avatars = value; return this; }
        public Builder enchants(EnchantBridge value) { enchants = value; return this; }
        public Builder items(ItemBridge value) { items = value; return this; }
        public Builder nameTags(NameTagBridge value) { nameTags = value; return this; }
        public Builder packFormat(PackFormatBridge value) { packFormat = value; return this; }
        public Builder registries(RegistryBridge value) { registries = value; return this; }
        public Builder text(TextBridge value) { text = value; return this; }

        public VersionBridge build() {
            return new VersionBridge(id, attributes, avatars, enchants, items, nameTags, packFormat, registries, text);
        }
    }
}
