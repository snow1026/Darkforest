package io.github.lumpq.darkforest.mappings.registry;

import io.github.lumpq.darkforest.registry.adapter.RegistryAdapter;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;

import java.lang.reflect.Method;
import java.util.Objects;

public abstract class PaperRegistryAdapter implements RegistryAdapter {
    private final String minecraftVersion;

    protected PaperRegistryAdapter(String minecraftVersion) {
        this.minecraftVersion = Objects.requireNonNull(minecraftVersion, "minecraftVersion");
    }

    @Override
    public String minecraftVersion() {
        return minecraftVersion;
    }

    @Override
    public NamespacedKey materialKey(Material material) {
        return key(material);
    }

    @Override
    public NamespacedKey attributeKey(Attribute attribute) {
        return key(attribute);
    }

    @Override
    public Iterable<Sound> sounds() {
        return Registry.SOUNDS;
    }

    @Override
    public NamespacedKey soundKey(Sound sound) {
        return key(Registry.SOUNDS, sound);
    }

    @Override
    public Iterable<Particle> particles() {
        return Registry.PARTICLE_TYPE;
    }

    @Override
    public Particle particle(NamespacedKey key) {
        return Registry.PARTICLE_TYPE.get(key);
    }

    @Override
    public NamespacedKey particleKey(Particle particle) {
        return key(Registry.PARTICLE_TYPE, particle);
    }

    @Override
    public <T> GameRule<T> gameRule(String key, String modernField, String legacyField, Class<T> valueType) {
        GameRule<?> rule = registeredGameRule(key);
        if (rule == null) rule = gameRuleField("org.bukkit.GameRules", modernField);
        if (rule == null) rule = gameRuleField(GameRule.class.getName(), legacyField);
        if (rule == null || !valueType.equals(gameRuleType(rule))) return null;
        @SuppressWarnings("unchecked")
        GameRule<T> typedRule = (GameRule<T>) rule;
        return typedRule;
    }

    private static GameRule<?> registeredGameRule(String key) {
        try {
            Object registry = Registry.class.getField("GAME_RULE").get(null);
            Method get = Registry.class.getMethod("get", NamespacedKey.class);
            Object rule = get.invoke(registry, NamespacedKey.fromString(key));
            return rule instanceof GameRule<?> gameRule ? gameRule : null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static NamespacedKey key(Registry<?> registry, Object value) {
        try {
            Method method = Registry.class.getMethod("getKey", Object.class);
            Object result = method.invoke(registry, value);
            if (result instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        return key(value);
    }

    private static NamespacedKey key(Object value) {
        Objects.requireNonNull(value, "value");
        try {
            Object result = value.getClass().getMethod("key").invoke(value);
            if (result instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        try {
            Object result = Class.forName("org.bukkit.Keyed").getMethod("getKey").invoke(value);
            if (result instanceof NamespacedKey key) return key;
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        throw new IllegalArgumentException("Value is not registered: " + value);
    }

    private static GameRule<?> gameRuleField(String className, String fieldName) {
        if (fieldName == null || fieldName.isBlank()) return null;
        try {
            Object rule = Class.forName(className).getField(fieldName).get(null);
            return rule instanceof GameRule<?> gameRule ? gameRule : null;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }

    private static Class<?> gameRuleType(GameRule<?> rule) {
        try {
            return (Class<?>) GameRule.class.getMethod("getType").invoke(rule);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return null;
        }
    }
}
