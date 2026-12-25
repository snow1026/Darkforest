package io.github.lumpq.darkforest.core.game;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Notice;
import io.github.lumpq.darkforest.core.common.Patterns;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Names;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.JsonFile;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 얻을 수 없는 아이템(겉날개, 엔더 상자 등)과 불사의 토템 재사용 대기 시간. 설정은 world.yml의 item-rules */
public final class ItemRules implements Listener {
    public static final String BYPASS = "darkforest.item-rules.bypass";
    private static final long NOTICE_INTERVAL = 2000;

    /** 토템을 다시 쓸 수 있는 시각. 재접속하거나 서버를 껐다 켜도 유지 */
    private static final class Cooldowns {
        Map<String, Long> totem = new HashMap<>();
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final Notice notice;
    private final JsonFile<Cooldowns> file;
    private final Map<UUID, Long> totems = new ConcurrentHashMap<>();
    private final Map<UUID, Long> notified = new ConcurrentHashMap<>();

    public ItemRules(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.notice = new Notice(plugin, "item-rules.messages");
        this.file = new JsonFile<>(plugin.getDataFolder().toPath().resolve("game/cooldowns.json"), Cooldowns.class, Cooldowns::new, plugin.getLogger());
        Cooldowns saved = file.load();
        long now = System.currentTimeMillis();
        if (saved.totem != null) saved.totem.forEach((id, until) -> {
            if (until != null && until > now) totems.put(UUID.fromString(id), until);
        });
    }

    /** 게임을 멈춘 만큼 토템 대기 시간을 미룸 */
    public void delay(long from, long length) {
        totems.replaceAll((id, until) -> until > from ? until + length : until);
        save();
    }

    // ------------------------------------------------------------ 금지 아이템
    private boolean active(String part) {
        var config = plugin.getConfig();
        return config.getBoolean("item-rules.banned.enabled", true) && config.getBoolean("item-rules.banned.block." + part, true)
                && (!config.getBoolean("item-rules.banned.only-during-game", false) || darkforest.game().isRunning());
    }

    private boolean listed(Material material) {
        return plugin.getConfig().getStringList("item-rules.banned.items").stream().anyMatch(rule -> Patterns.glob(rule).matcher(material.name()).matches());
    }

    /** 정찰용 겉날개와 items.yml 에 정의한 아이템은 금지하지 않음 */
    private boolean banned(ItemStack item) {
        if (ItemUtil.isEmpty(item) || !listed(item.getType())) return false;
        if (darkforest.pylonMenus() != null && darkforest.pylonMenus().scout().locked(item)) return false;
        return !plugin.getConfig().getBoolean("item-rules.banned.allow-custom-items", true) || darkforest.items().idOf(item) == null;
    }

    private boolean exempt(HumanEntity player) {
        return player.hasPermission(BYPASS) || player.getGameMode() == GameMode.CREATIVE && plugin.getConfig().getBoolean("item-rules.banned.allow-creative", true);
    }

    private boolean denied(HumanEntity player, String part, ItemStack item) {
        return active(part) && banned(item) && !exempt(player);
    }

    private void tell(HumanEntity human, String key, Material material) {
        if (!(human instanceof Player player)) return;
        long now = System.currentTimeMillis();
        Long last = notified.get(player.getUniqueId());
        if (last != null && now - last < NOTICE_INTERVAL) return;
        notified.put(player.getUniqueId(), now);
        notice.send(player, key, Var.mini("item", Names.material(material)));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCraft(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (denied(event.getView().getPlayer(), "craft", result)) event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCrafter(CrafterCraftEvent event) {
        if (active("craft") && banned(event.getResult())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent event) {
        if (active("loot")) event.getLoot().removeIf(this::banned);
    }

    /** 섬세한 손길로 캔 엔더 상자 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        if (active("loot") && !exempt(event.getPlayer())) event.getItems().removeIf(item -> banned(item.getItemStack()));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        ItemStack item = event.getItem().getItemStack();
        if (event.getEntity() instanceof Player player ? !denied(player, "pickup", item) : !(active("pickup") && banned(item))) return;
        event.setCancelled(true);
        if (event.getEntity() instanceof Player player) tell(player, "banned", item.getType());
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryPickupItemEvent event) {
        if (active("pickup") && banned(event.getItem().getItemStack())) event.setCancelled(true);
    }

    /** 엔드 배의 아이템 액자에 걸린 겉날개 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFrame(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof ItemFrame frame)) return;
        Entity source = event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : event.getDamager();
        if (!(source instanceof Player player) || !denied(player, "container", frame.getItem())) return;
        event.setCancelled(true);
        tell(player, "banned", frame.getItem().getType());
    }

    /** 상자 등 월드에 있는 보관함에서 꺼내기. 플러그인 창의 버튼은 위치가 없으므로 건드리지 않음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTake(InventoryClickEvent event) {
        if (event.getClickedInventory() == null || event.getRawSlot() >= event.getView().getTopInventory().getSize()
                || event.getClickedInventory().getLocation() == null || !denied(event.getWhoClicked(), "container", event.getCurrentItem())) return;
        Material material = event.getCurrentItem().getType();
        event.setCancelled(true);
        tell(event.getWhoClicked(), "banned", material);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!denied(event.getPlayer(), "use", event.getItemInHand())) return;
        event.setCancelled(true);
        tell(event.getPlayer(), "banned-use", event.getItemInHand().getType());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onOpen(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || event.getClickedBlock().getType() != Material.ENDER_CHEST
                || !active("use") || !listed(Material.ENDER_CHEST) || exempt(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        tell(event.getPlayer(), "banned-use", Material.ENDER_CHEST);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (!event.isGliding() || !(event.getEntity() instanceof Player player)) return;
        ItemStack chest = player.getInventory().getChestplate();
        if (!denied(player, "use", chest)) return;
        event.setCancelled(true);
        tell(player, "banned-use", chest.getType());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseArmorEvent event) {
        if (active("use") && banned(event.getItem())) event.setCancelled(true);
    }

    // ------------------------------------------------------------ 불사의 토템
    private boolean totemRule() {
        var config = plugin.getConfig();
        return config.getBoolean("item-rules.totem-cooldown.enabled", true)
                && (!config.getBoolean("item-rules.totem-cooldown.only-during-game", false) || darkforest.game().isRunning());
    }

    private Duration totemCooldown() {
        return Durations.parse(plugin.getConfig().getString("item-rules.totem-cooldown.duration", "5m"), Duration.ofMinutes(5));
    }

    /** 플레이어 자신이나 접속 종료 아바타의 주인. 규칙을 적용하지 않으면 null */
    private UUID holder(Entity entity) {
        if (entity instanceof Player player) return player.hasPermission(BYPASS) ? null : player.getUniqueId();
        return darkforest.avatarManager() == null || !plugin.getConfig().getBoolean("item-rules.totem-cooldown.include-avatar", true) ? null
                : darkforest.avatarManager().ownerOf(entity);
    }

    /** 토템을 들고 있지 않으면 이미 취소된 상태로 발생하므로 실제로 쓰려는 경우만 확인 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        UUID id = totemRule() ? holder(event.getEntity()) : null;
        long left = id == null ? 0 : totems.getOrDefault(id, 0L) - System.currentTimeMillis();
        if (left <= 0) return;
        event.setCancelled(true);
        if (event.getEntity() instanceof Player player) notice.send(player, "totem-cooldown", Var.text("time", Durations.format(Duration.ofSeconds((left + 999) / 1000))));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotemUsed(EntityResurrectEvent event) {
        UUID id = totemRule() ? holder(event.getEntity()) : null;
        if (id == null || totemCooldown().isZero()) return;
        totems.put(id, System.currentTimeMillis() + totemCooldown().toMillis());
        save();
        if (event.getEntity() instanceof Player player) {
            notice.send(player, "totem-used", Var.text("time", Durations.format(totemCooldown())));
            Scheduler.runEntity(plugin, player, () -> show(player));
        }
    }

    /** 토템 아이콘에 남은 시간을 표시 */
    private void show(Player player) {
        long left = totemRule() ? totems.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis() : 0;
        if (left > 0) player.setCooldown(Material.TOTEM_OF_UNDYING, (int) Math.min(Integer.MAX_VALUE, left / 50));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { show(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { notified.remove(event.getPlayer().getUniqueId()); }

    private synchronized void save() {
        long now = System.currentTimeMillis();
        totems.values().removeIf(until -> until <= now);
        Cooldowns data = new Cooldowns();
        totems.forEach((id, until) -> data.totem.put(id.toString(), until));
        file.save(data);
    }
}
