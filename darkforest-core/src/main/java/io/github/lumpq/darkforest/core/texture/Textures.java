package io.github.lumpq.darkforest.core.texture;

import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.pack.FontTexture;
import io.github.lumpq.snowlib.pack.GuiTexture;
import io.github.lumpq.snowlib.pack.ItemTexture;
import io.github.lumpq.snowlib.pack.PluginPack;
import io.github.lumpq.snowlib.pack.TextureSource;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Darkforest의 텍스처를 SnowLib 서버 리소스팩에 등록합니다. 팩 빌드와 배포는 SnowLibrary가 맡습니다.
 *
 * <p>ID는 {@code darkforest:gui/<이름>}과 {@code darkforest:item/<이름>}입니다. 서버 관리자가
 * {@code plugins/Darkforest/pack}에 SnowLibrary와 같은 구조로 넣은 파일도 함께 등록합니다.
 */
@SuppressWarnings("unused")
public final class Textures implements Listener {
    /** 창 줄 수에 맞춰 그린 이미지라 줄 수가 다르면 사용하지 않음 */
    private static final List<String> GUIS = List.of("enhance", "enchant", "lock_2", "lock_3", "lock_4", "lock_5", "lock_6",
            "pylon_menu", "pylon_recruit", "pylon_revive", "pylon_shop", "pylon_gift", "pylon_list", "pylon_alerts");
    /** 여러 사람이 함께 쓰는 창고 창은 SnowGui가 아니라서 배경을 글자 이미지로 등록함 */
    private static final String STORAGE = "pylon_storage";
    private static final int STORAGE_HEIGHT = 192;
    /** 창 제목의 글자 기준선은 창 위에서 13픽셀 */
    private static final int STORAGE_ASCENT = 25;
    /** 덩굴이 창 밖으로 뻗도록 이미지 둘레에 둔 여백 */
    private static final int MARGIN = 12;
    private static final List<String> ITEMS = List.of("enhance_stone", "enchant_dust", "protect_stone",
            "button_enhance", "button_enhance_off", "button_max", "button_info", "button_roll", "button_roll_off",
            "button_lock", "button_lock_off", "button_back", "slot_hint",
            "tome_free", "tome_locked", "tome_unlockable", "tome_cursed", "tome_limit",
            "pylon_recruit", "pylon_revive", "pylon_shop", "pylon_scout", "pylon_gift", "pylon_storage", "pylon_draw",
            "pylon_members", "pylon_log", "pylon_alerts", "pylon_redeem");

    private final JavaPlugin plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();

    public Textures(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** SnowLibrary의 첫 빌드에 포함되도록 플러그인이 켜질 때 호출 */
    public void register() {
        for (String name : GUIS) {
            GuiTexture.builder(plugin, "gui/" + name).source(TextureSource.resource(plugin, "textures/gui/" + name + ".png")).offset(-MARGIN, -MARGIN).build();
        }
        for (String name : ITEMS) {
            ItemTexture.builder(plugin, "item/" + name).source(TextureSource.resource(plugin, "textures/item/" + name + ".png")).build();
        }
        FontTexture.from(plugin, "gui/" + STORAGE, TextureSource.resource(plugin, "textures/gui/" + STORAGE + ".png"), STORAGE_HEIGHT, STORAGE_ASCENT);
        try {
            Files.createDirectories(plugin.getDataFolder().toPath().resolve("pack"));
            PluginPack.builder(plugin).components("pack").register();
        } catch (IOException e) {
            plugin.getLogger().warning("pack 폴더를 만들지 못했습니다: " + e.getMessage());
        }
    }

    public int count() { return GUIS.size() + ITEMS.size() + 1; }

    public Collection<String> itemNames() { return ITEMS; }

    /** 서버 팩이 꺼져 있으면 텍스처를 쓰는 아이템과 창을 만들지 않음 */
    public boolean enabled() {
        return Snow.get().pack().enabled() && plugin.getConfig().getBoolean("textures.enabled", true);
    }

    /** 팩을 적용한 플레이어인지. 적용하지 않은 플레이어에게는 바닐라 아이템으로 그린 창을 보여 줌 */
    public boolean visibleTo(Player player) {
        return enabled() && loaded.contains(player.getUniqueId());
    }

    /** namespace를 생략하면 Darkforest의 텍스처 */
    public static String id(String name) {
        String value = name.trim().toLowerCase(Locale.ROOT);
        return value.contains(":") ? value : "darkforest:" + value;
    }

    /** 플레이어에게 보여 줄 창 배경. 사용할 수 없으면 null */
    public GuiTexture gui(Player player, String name) {
        return visibleTo(player) ? GuiTexture.fromId(id(name)) : null;
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> loaded.add(event.getPlayer().getUniqueId());
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, DISCARDED, INVALID_URL -> loaded.remove(event.getPlayer().getUniqueId());
            default -> { } // 받는 중
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { loaded.remove(event.getPlayer().getUniqueId()); }
}
