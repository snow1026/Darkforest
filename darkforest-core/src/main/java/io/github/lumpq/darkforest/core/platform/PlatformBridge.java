package io.github.lumpq.darkforest.core.platform;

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

/**
 * SnowLib이 제공하지 않으면서 서버 플랫폼마다 API가 다른 기능입니다.
 * 표시 문자열은 모두 MiniMessage입니다. 메시지, 아이템, GUI, 작업 예약은 SnowLib을 직접 사용하세요.
 */
public interface PlatformBridge {
    /** paper, spigot, folia */
    String name();

    // ---- 아이템 읽기 ----
    /** 직접 지은 이름. 없으면 null */
    String customName(ItemMeta meta);
    List<String> lore(ItemMeta meta);
    /** 마우스를 올렸을 때 아이템 정보를 보여 주는 문자열. 지원하지 않으면 name 그대로 */
    String hoverItem(String name, ItemStack item);
    /** 플레이어 언어로 번역되는 문자열. 지원하지 않으면 fallback에 args를 넣음 */
    String translate(String key, String fallback, String... args);
    byte[] serialize(ItemStack item);
    ItemStack deserialize(byte[] bytes) throws IOException, ClassNotFoundException;
    Inventory inventory(InventoryHolder holder, int size, String title);

    // ---- 이름과 접속 ----
    void entityName(Entity entity, String mini);
    /** 채팅 이름과 머리 위 이름 */
    void playerName(Player player, String mini);
    void listName(Player player, String mini);
    void listFooter(Player player, String mini);
    void kick(Player player, String mini);
    void disallow(AsyncPlayerPreLoginEvent event, AsyncPlayerPreLoginEvent.Result result, String mini);
    /** 접속 메시지를 바꿈. 다른 플러그인이 메시지를 껐으면 그대로 둠 */
    void joinMessage(PlayerJoinEvent event, String mini);

    /**
     * 표지판 편집 창으로 네 줄을 입력받음. 플레이어를 소유한 스레드에서 호출하고 같은 스레드에서 결과를 받음
     *
     * @return 창을 열 수 없으면 false
     */
    boolean signInput(JavaPlugin plugin, Player player, List<String> lines, Consumer<List<String>> done);

    // ---- 스킨 ----
    /** 접속 중인 플레이어의 스킨. 없으면 null */
    Skin skinOf(Player player);
    /** 저장된 프로필 또는 Mojang에서 조회. 찾지 못하면 null로 완료 */
    CompletableFuture<Skin> findSkin(UUID id, String name);
    /** 이름에 해당하는 계정. 없으면 null로 완료 */
    CompletableFuture<Account> findAccount(String name);
    void skin(Player player, Skin skin);
    void skin(Mannequin mannequin, UUID id, String name, Skin skin);

    record Account(UUID id, String name) {}

    // ---- 서버 구조 ----
    /** 서버를 껐다 켜면 사라지는 속성 변경. 지원하지 않는 플랫폼에서는 저장되므로 다시 만날 때 정리해야 함 */
    void addTransient(AttributeInstance instance, AttributeModifier modifier);

    /** 청크를 불러온 뒤 완료. Spigot은 메인 스레드에서 바로 불러옴 */
    CompletableFuture<Void> loadChunk(World world, int x, int z);

    /** 실행 중에 월드를 새로 만들 수 있는지. Folia는 불가능 */
    default boolean canCreateWorlds() { return true; }
}
