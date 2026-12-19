package io.github.lumpq.darkforest.adapter;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.attribute.adapter.AttributeAdapter;
import io.github.lumpq.darkforest.avatar.adapter.AvatarAdapter;
import io.github.lumpq.darkforest.enchant.adapter.EnchantAdapter;
import io.github.lumpq.darkforest.item.adapter.ItemAdapter;
import io.github.lumpq.darkforest.nametag.NameTagMappingResolver;
import io.github.lumpq.darkforest.nametag.adapter.NameTagAdapter;
import io.github.lumpq.darkforest.pack.adapter.PackFormatAdapter;
import io.github.lumpq.darkforest.registry.adapter.RegistryAdapter;
import io.github.lumpq.darkforest.text.adapter.TextAdapter;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PaperAdapterRegistryTest {
    @Test
    void loadsAllDomainAdaptersFromTheRequestedVersionDescriptor() {
        PaperAdapterRegistry registry = registry("26.3", "26.3");

        assertEquals("26.3", registry.minecraftVersion());
        assertInstanceOf(StubAdapter.class, registry.enchant());
        assertInstanceOf(StubAdapter.class, registry.registry());
        assertInstanceOf(StubAdapter.class, registry.item());
        assertInstanceOf(StubAdapter.class, registry.avatar());
        assertInstanceOf(StubAdapter.class, registry.text());
        assertInstanceOf(StubAdapter.class, registry.attribute());
        assertInstanceOf(StubAdapter.class, registry.nameTag());
        assertInstanceOf(StubAdapter.class, registry.packFormat());
    }

    @Test
    void rejectsUnsupportedVersionsAndDescriptorVersionMismatches() {
        assertThrows(IllegalArgumentException.class, () -> PaperAdapterRegistry.load("26/3", getClass().getClassLoader()));
        assertThrows(IllegalStateException.class, () -> registry("26.2", "26.3"));
    }

    @Test
    void failsClearlyWhenNoDescriptorExists() {
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            @Override
            public InputStream getResourceAsStream(String name) {
                if (name.startsWith("META-INF/darkforest/adapters/")) return null;
                return super.getResourceAsStream(name);
            }
        };
        assertThrows(IllegalStateException.class, () -> PaperAdapterRegistry.load("26.3", loader));
    }

    private static PaperAdapterRegistry registry(String requested, String declared) {
        String adapter = StubAdapter.class.getName();
        String descriptor = "version=" + declared + "\n"
                + "enchant=" + adapter + "\nregistry=" + adapter + "\nitem=" + adapter
                + "\navatar=" + adapter + "\ntext=" + adapter + "\nattribute=" + adapter
                + "\nnametag=" + adapter + "\npack=" + adapter;
        byte[] bytes = descriptor.getBytes(StandardCharsets.ISO_8859_1);
        String path = "META-INF/darkforest/adapters/" + requested + ".properties";
        ClassLoader loader = new ClassLoader(PaperAdapterRegistryTest.class.getClassLoader()) {
            @Override
            public InputStream getResourceAsStream(String name) {
                return path.equals(name) ? new ByteArrayInputStream(bytes) : super.getResourceAsStream(name);
            }
        };
        return PaperAdapterRegistry.load(requested, loader);
    }

    public static final class StubAdapter implements EnchantAdapter, RegistryAdapter, ItemAdapter, AvatarAdapter,
            TextAdapter, AttributeAdapter, NameTagAdapter, PackFormatAdapter {
        @Override public String minecraftVersion() { return "26.3"; }
        @Override public Iterable<Enchantment> enchantments() { return List.of(); }
        @Override public Enchantment enchantment(NamespacedKey key) { return null; }
        @Override public NamespacedKey key(Enchantment enchantment) { return null; }
        @Override public boolean canEnchantItem(Enchantment enchantment, ItemStack item) { return false; }
        @Override public NamespacedKey materialKey(Material material) { return null; }
        @Override public NamespacedKey attributeKey(Attribute attribute) { return null; }
        @Override public Iterable<Sound> sounds() { return List.of(); }
        @Override public NamespacedKey soundKey(Sound sound) { return null; }
        @Override public Iterable<Particle> particles() { return List.of(); }
        @Override public Particle particle(NamespacedKey key) { return null; }
        @Override public NamespacedKey particleKey(Particle particle) { return null; }
        @Override public <T> GameRule<T> gameRule(String key, String modernField, String legacyField, Class<T> type) { return null; }
        @Override public boolean hasCustomModelData(ItemMeta meta) { return false; }
        @Override public boolean supportsCustomModelDataComponent() { return false; }
        @Override public boolean matchesCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) { return false; }
        @Override public void setCustomModelData(ItemMeta meta, List<Float> floats, List<String> strings) {}
        @Override public boolean hasItemModel(ItemMeta meta) { return false; }
        @Override public boolean supportsItemModel() { return false; }
        @Override public Object itemModel(ItemMeta meta) { return null; }
        @Override public void setItemModel(ItemMeta meta, Object model) {}
        @Override public void setGlintOverride(ItemMeta meta, Boolean glint) {}
        @Override public boolean setHideTooltip(ItemMeta meta, boolean hide) { return false; }
        @Override public ItemStack tridentItem(Trident trident) { return null; }
        @Override public void setTridentItem(Trident trident, ItemStack item) {}
        @Override public void setProfile(Mannequin mannequin, PlayerProfile profile) {}
        @Override public void setPose(Mannequin mannequin, String pose) {}
        @Override public Component displayName(ItemMeta meta) { return null; }
        @Override public List<Component> lore(ItemMeta meta) { return List.of(); }
        @Override public void displayName(ItemMeta meta, Component component) {}
        @Override public void lore(ItemMeta meta, List<Component> components) {}
        @Override public void customName(Entity entity, Component component) {}
        @Override public void displayName(Player player, Component component) {}
        @Override public void playerListName(Player player, Component component) {}
        @Override public void playerListFooter(Player player, Component component) {}
        @Override public int ping(Player player) { return 0; }
        @Override public void showTitle(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {}
        @Override public void actionBar(Player player, Component component) {}
        @Override public void kick(Player player, Component component) {}
        @Override public Inventory createInventory(InventoryHolder holder, int size, Component title) { return null; }
        @Override public void send(CommandSender sender, Component component) {}
        @Override public void playSound(Player player, Key key, SoundCategory category, float volume, float pitch) {}
        @Override public void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, Component message) {}
        @Override public boolean teleportAsync(Player player, Location destination) { return false; }
        @Override public Attribute lookup(String name) { return null; }
        @Override public NamespacedKey key(Attribute attribute) { return null; }
        @Override public void setModifier(AttributeInstance instance, NamespacedKey key, AttributeModifier.Operation operation, double amount, EquipmentSlotGroup slotGroup) {}
        @Override public List<ModifierEntry> defaultModifiers(ItemStack item, EquipmentSlot slot) { return List.of(); }
        @Override public AutoCloseable install(Plugin plugin, NameTagMappingResolver resolver) { return () -> {}; }
        @Override public PackFormatAdapter.Format minimumSupportedPackFormat() {
            return new PackFormatAdapter.Format(46, null);
        }
        @Override public PackFormatAdapter.Format maximumSupportedPackFormat() {
            return new PackFormatAdapter.Format(9999, null);
        }
        @Override public boolean modernMetadata() { return true; }
    }
}
