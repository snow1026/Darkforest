package io.github.lumpq.darkforest.platform.paper;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.core.platform.ItemStreams;
import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.platform.Skin;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Paper 구현입니다. MiniMessage를 그대로 사용하므로 번역 키와 마우스 툴팁을 모두 지원합니다. */
public class PaperBridge implements PlatformBridge {
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private PaperSignInput input;

    @Override public String name() { return "paper"; }

    // ---- 아이템 ----
    @Override
    public String customName(ItemMeta meta) {
        Component name = meta.displayName();
        return name == null ? null : MINI.serialize(name);
    }

    @Override
    public List<String> lore(ItemMeta meta) {
        List<Component> lore = meta.lore();
        return lore == null ? List.of() : lore.stream().map(PaperBridge::line).toList();
    }

    /** 다시 쓸 때 기울임이 기본으로 꺼지므로, 바닐라 기본 기울임이던 줄은 명시해 둠 */
    private static String line(Component line) {
        String mini = MINI.serialize(line);
        return line.decoration(TextDecoration.ITALIC) == TextDecoration.State.NOT_SET ? "<i>" + mini : mini;
    }

    @Override
    public String hoverItem(String name, ItemStack item) {
        try {
            String hover = MINI.serialize(Component.empty().append(MINI.deserialize(name)).hoverEvent(item.asHoverEvent()));
            return hover.indexOf('%') < 0 ? hover : name; // 아이템 정보에 PlaceholderAPI 치환자가 섞이는 것을 막음
        } catch (RuntimeException | LinkageError e) {
            return name;
        }
    }

    @Override
    public String translate(String key, String fallback, String... args) {
        StringBuilder tag = new StringBuilder("<lang_or:").append(quote(key)).append(':').append(quote(fallback));
        for (String arg : args) tag.append(':').append(quote(arg));
        return tag.append('>').toString();
    }

    private static String quote(String value) {
        return "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    @Override public byte[] serialize(ItemStack item) { return item.serializeAsBytes(); }

    @Override
    public ItemStack deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        return ItemStreams.matches(bytes) ? ItemStreams.read(bytes) : ItemStack.deserializeBytes(bytes);
    }

    @Override
    public Inventory inventory(InventoryHolder holder, int size, String title) {
        return Bukkit.createInventory(holder, size, MINI.deserialize(title));
    }

    // ---- 이름과 접속 ----
    @Override public void entityName(Entity entity, String mini) { entity.customName(MINI.deserialize(mini)); }

    @Override
    public void playerName(Player player, String mini) {
        Component name = MINI.deserialize(mini);
        player.displayName(name);
        player.customName(name);
        player.setCustomNameVisible(true);
    }

    @Override public void listName(Player player, String mini) { player.playerListName(MINI.deserialize(mini)); }
    @Override public void listFooter(Player player, String mini) { player.sendPlayerListFooter(MINI.deserialize(mini)); }
    @Override public void kick(Player player, String mini) { player.kick(MINI.deserialize(mini)); }

    @Override
    public void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, String mini) {
        event.disallow(result, MINI.deserialize(mini));
    }

    @Override
    public void joinMessage(PlayerJoinEvent event, String mini) {
        if (event.joinMessage() != null) event.joinMessage(MINI.deserialize(mini));
    }

    @Override
    public synchronized boolean signInput(JavaPlugin plugin, Player player, List<String> lines, Consumer<List<String>> done) {
        if (input == null) {
            input = new PaperSignInput();
            Bukkit.getPluginManager().registerEvents(input, plugin);
        }
        input.open(player, lines, done);
        return true;
    }

    // ---- 스킨 ----
    @Override public Skin skinOf(Player player) { return Skin.of(player.getPlayerProfile()); }

    @Override
    public CompletableFuture<Skin> findSkin(UUID id, String name) {
        return Bukkit.createProfile(id, name).update().thenApply(Skin::of);
    }

    @Override
    public CompletableFuture<Account> findAccount(String name) {
        return Bukkit.createProfile(name).update().thenApply(profile -> profile.getId() == null ? null
                : new Account(profile.getId(), profile.getName() == null ? name : profile.getName()));
    }

    @Override
    public void skin(Player player, Skin skin) {
        PlayerProfile profile = player.getPlayerProfile();
        skin.applyTo(profile);
        player.setPlayerProfile(profile);
    }

    @Override
    public void skin(Mannequin mannequin, UUID id, String name, Skin skin) {
        PlayerProfile profile = Bukkit.createProfile(id, name);
        skin.applyTo(profile);
        mannequin.setProfile(ResolvableProfile.resolvableProfile(profile));
    }

    @Override
    public void addTransient(AttributeInstance instance, AttributeModifier modifier) {
        instance.addTransientModifier(modifier);
    }

    @Override
    public CompletableFuture<Void> loadChunk(World world, int x, int z) {
        return world.getChunkAtAsync(x, z).thenApply(chunk -> null);
    }
}
