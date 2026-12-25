package io.github.lumpq.darkforest.core.enhance.lore;

import org.bukkit.NamespacedKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class VanillaRendererTest {
    @Test
    void omitsMinecraftNamespaceFromAttributeTranslationKey() {
        assertEquals("attribute.name.generic.attack_damage",
                VanillaRenderer.attributeTranslationKey(NamespacedKey.minecraft("generic.attack_damage")));
    }

    @Test
    void keepsModNamespaceInAttributeTranslationKey() {
        assertEquals("attribute.name.examplemod.weapon_damage",
                VanillaRenderer.attributeTranslationKey(NamespacedKey.fromString("examplemod:weapon_damage")));
    }
}