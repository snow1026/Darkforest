package io.github.lumpq.darkforest.core.version.registry;

import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

public interface RegistryBridge {
    NamespacedKey materialKey(Material material);
    NamespacedKey attributeKey(Attribute attribute);
    Iterable<Sound> sounds();
    NamespacedKey soundKey(Sound sound);
    Iterable<Particle> particles();
    Particle particle(NamespacedKey key);
    NamespacedKey particleKey(Particle particle);
    <T> GameRule<T> gameRule(String key, String modernField, String legacyField, Class<T> valueType);
}
