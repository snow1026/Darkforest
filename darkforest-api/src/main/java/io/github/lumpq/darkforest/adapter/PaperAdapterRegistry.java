package io.github.lumpq.darkforest.adapter;

import io.github.lumpq.darkforest.attribute.adapter.AttributeAdapter;
import io.github.lumpq.darkforest.avatar.adapter.AvatarAdapter;
import io.github.lumpq.darkforest.enchant.adapter.EnchantAdapter;
import io.github.lumpq.darkforest.item.adapter.ItemAdapter;
import io.github.lumpq.darkforest.nametag.adapter.NameTagAdapter;
import io.github.lumpq.darkforest.pack.adapter.PackFormatAdapter;
import io.github.lumpq.darkforest.registry.adapter.RegistryAdapter;
import io.github.lumpq.darkforest.text.adapter.TextAdapter;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.Properties;
import java.util.regex.Pattern;

public final class PaperAdapterRegistry {
    private static final String DESCRIPTOR_DIRECTORY = "META-INF/darkforest/adapters/";
    private static final Pattern VERSION = Pattern.compile("[0-9]+(?:\\.[0-9]+)*");

    private final String minecraftVersion;
    private final EnchantAdapter enchant;
    private final RegistryAdapter registry;
    private final ItemAdapter item;
    private final AvatarAdapter avatar;
    private final TextAdapter text;
    private final AttributeAdapter attribute;
    private final NameTagAdapter nameTag;
    private final PackFormatAdapter packFormat;

    private PaperAdapterRegistry(String minecraftVersion, ClassLoader classLoader) {
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        Objects.requireNonNull(classLoader, "classLoader");
        if (!VERSION.matcher(minecraftVersion).matches()) {
            throw new IllegalArgumentException("Invalid Minecraft version: " + minecraftVersion);
        }
        this.minecraftVersion = minecraftVersion;
        String resource = DESCRIPTOR_DIRECTORY + minecraftVersion + ".properties";
        Properties properties = loadProperties(classLoader, resource);
        if (!minecraftVersion.equals(properties.getProperty("version"))) {
            throw new IllegalStateException("Descriptor version does not match requested Minecraft version: " + resource);
        }
        enchant = load(classLoader, resource, properties, "enchant", EnchantAdapter.class);
        registry = load(classLoader, resource, properties, "registry", RegistryAdapter.class);
        item = load(classLoader, resource, properties, "item", ItemAdapter.class);
        avatar = load(classLoader, resource, properties, "avatar", AvatarAdapter.class);
        text = load(classLoader, resource, properties, "text", TextAdapter.class);
        attribute = load(classLoader, resource, properties, "attribute", AttributeAdapter.class);
        nameTag = load(classLoader, resource, properties, "nametag", NameTagAdapter.class);
        packFormat = load(classLoader, resource, properties, "pack", PackFormatAdapter.class);
    }

    public static PaperAdapterRegistry load(String minecraftVersion, ClassLoader classLoader) {
        return new PaperAdapterRegistry(minecraftVersion, classLoader == null
                ? PaperAdapterRegistry.class.getClassLoader() : classLoader);
    }

    public String minecraftVersion() { return minecraftVersion; }
    public EnchantAdapter enchant() { return enchant; }
    public RegistryAdapter registry() { return registry; }
    public ItemAdapter item() { return item; }
    public AvatarAdapter avatar() { return avatar; }
    public TextAdapter text() { return text; }
    public AttributeAdapter attribute() { return attribute; }
    public NameTagAdapter nameTag() { return nameTag; }
    public PackFormatAdapter packFormat() { return packFormat; }

    private static Properties loadProperties(ClassLoader loader, String resource) {
        try (InputStream input = loader.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("No Paper adapter descriptor: " + resource);
            Properties properties = new Properties();
            properties.load(input);
            return properties;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read Paper adapter descriptor: " + resource, exception);
        }
    }

    private static <T extends VersionedAdapter> T load(ClassLoader loader, String resource,
                                                        Properties properties, String key, Class<T> contract) {
        String className = properties.getProperty(key);
        if (className == null || className.isBlank()) {
            throw new IllegalStateException("Missing '" + key + "' adapter in " + resource);
        }
        try {
            T adapter = Class.forName(className.trim(), true, loader).asSubclass(contract)
                    .getDeclaredConstructor().newInstance();
            if (!properties.getProperty("version", "").equals(adapter.minecraftVersion())) {
                throw new IllegalStateException("Adapter version mismatch for '" + key + "' in " + resource);
            }
            return adapter;
        } catch (ReflectiveOperationException | ClassCastException exception) {
            throw new IllegalStateException("Unable to load '" + key + "' adapter from " + resource, exception);
        }
    }
}