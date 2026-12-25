package io.github.lumpq.darkforest.platform.spigot;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.platform.ItemStreams;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.platform.Skin;
import io.github.lumpq.snowlib.text.SnowText;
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
import org.bukkit.profile.PlayerProfile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Spigot 구현입니다. Bukkit API가 § 문자열만 받으므로 색과 장식만 표시되고 번역 키와 마우스 툴팁은 쓸 수 없습니다.
 * 접속 중인 플레이어의 스킨을 바꾸는 API가 없어 가문 리더 스킨은 적용되지 않습니다.
 */
public final class SpigotBridge implements PlatformBridge {
    private final AtomicBoolean skinWarned = new AtomicBoolean();

    private SpigotSignInput input;

    @Override public String name() { return "spigot"; }

    private static String legacy(String mini) { return SnowText.of(mini).legacy(); }

    // ---- 아이템 ----
    @Override
    public String customName(ItemMeta meta) {
        return meta.hasDisplayName() ? LegacyMini.convert(meta.getDisplayName()) : null;
    }

    @Override
    public List<String> lore(ItemMeta meta) {
        List<String> lore = meta.getLore();
        if (lore == null) return List.of();
        // 색 코드 없이 시작하는 줄은 바닐라 기본 색과 기울임으로 표시되므로 다시 쓸 때도 유지
        return lore.stream().map(line -> (line.isEmpty() || line.startsWith("§") ? "" : "<dark_purple><i>") + LegacyMini.convert(line)).toList();
    }

    @Override public String hoverItem(String name, ItemStack item) { return name; }

    @Override
    public String translate(String key, String fallback, String... args) {
        String text = fallback;
        for (int i = 0; i < args.length; i++) {
            text = text.replace("%" + (i + 1) + "$s", args[i]);
            int next = text.indexOf("%s");
            if (next >= 0) text = text.substring(0, next) + args[i] + text.substring(next + 2);
        }
        return text;
    }

    @Override public byte[] serialize(ItemStack item) { return ItemStreams.write(item); }

    @Override
    public ItemStack deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        if (!ItemStreams.matches(bytes)) throw new IOException("Paper에서 저장한 아이템은 Spigot에서 읽을 수 없습니다.");
        return ItemStreams.read(bytes);
    }

    @Override
    public Inventory inventory(InventoryHolder holder, int size, String title) {
        return Bukkit.createInventory(holder, size, legacy(title));
    }

    // ---- 이름과 접속 ----
    @Override public void entityName(Entity entity, String mini) { entity.setCustomName(legacy(mini)); }

    @Override
    public void playerName(Player player, String mini) {
        String name = legacy(mini);
        player.setDisplayName(name);
        player.setCustomName(name);
        player.setCustomNameVisible(true);
    }

    @Override public void listName(Player player, String mini) { player.setPlayerListName(legacy(mini)); }
    @Override public void listFooter(Player player, String mini) { player.setPlayerListFooter(legacy(mini)); }
    @Override public void kick(Player player, String mini) { player.kickPlayer(legacy(mini)); }

    @Override
    public void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, String mini) {
        event.disallow(result, legacy(mini));
    }

    @Override
    public void joinMessage(PlayerJoinEvent event, String mini) {
        if (event.getJoinMessage() != null) event.setJoinMessage(legacy(mini));
    }

    @Override
    public synchronized boolean signInput(JavaPlugin plugin, Player player, List<String> lines, Consumer<List<String>> done) {
        if (input == null) {
            input = new SpigotSignInput(plugin);
            Bukkit.getPluginManager().registerEvents(input, plugin);
        }
        return input.open(player, lines, done);
    }

    // ---- 스킨 ----
    @Override public Skin skinOf(Player player) { return Skin.of(player.getPlayerProfile()); }

    @Override
    public CompletableFuture<Skin> findSkin(UUID id, String name) {
        return Bukkit.createPlayerProfile(id, name).update().thenApply(Skin::of);
    }

    @Override
    public CompletableFuture<Account> findAccount(String name) {
        return Bukkit.createPlayerProfile(name).update().thenApply(profile -> profile.getUniqueId() == null ? null
                : new Account(profile.getUniqueId(), profile.getName() == null ? name : profile.getName()));
    }

    @Override
    public void skin(Player player, Skin skin) {
        if (skinWarned.compareAndSet(false, true)) {
            Bukkit.getLogger().warning("[Darkforest] Spigot에는 플레이어 스킨을 바꾸는 API가 없어 가문 리더 스킨을 적용하지 않습니다.");
        }
    }

    @Override
    public void skin(Mannequin mannequin, UUID id, String name, Skin skin) {
        PlayerProfile profile = Bukkit.createPlayerProfile(id, name);
        skin.applyTo(profile);
        mannequin.setPlayerProfile(profile);
    }

    @Override
    public void addTransient(AttributeInstance instance, AttributeModifier modifier) {
        instance.addModifier(modifier); // 저장되는 수정자. 접속하거나 탈것에 탈 때 StatTicker가 남은 값을 정리함
    }

    @Override
    public CompletableFuture<Void> loadChunk(World world, int x, int z) {
        CompletableFuture<Void> loaded = new CompletableFuture<>();
        Scheduler.runGlobal(DarkforestImpl.get().plugin(), () -> {
            try {
                world.getChunkAt(x, z).load(true);
                loaded.complete(null);
            } catch (RuntimeException e) {
                loaded.completeExceptionally(e);
            }
        });
        return loaded;
    }
}
