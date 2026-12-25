package io.github.lumpq.darkforest.core.pylon;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.game.nether.Durations;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 정찰용 겉날개입니다. 준비 시간이 지나면 주변 구성원을 태우고 날아올라 겉날개로 활공합니다.
 * 비행 중에는 흉갑을 파일에 저장해 두므로 서버가 꺼져도 잃어버리지 않습니다.
 */
public final class ScoutService implements Listener {
    private static final class Flight {
        final List<Player> passengers = new ArrayList<>();
        long started = System.currentTimeMillis();
        boolean finished;
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final PylonService pylons;
    private final NamespacedKey key;
    private final Map<UUID, Integer> preparing = new ConcurrentHashMap<>();
    private final Map<UUID, Flight> flights = new ConcurrentHashMap<>();
    private final Map<UUID, Long> noFall = new ConcurrentHashMap<>();

    ScoutService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.pylons = darkforest.pylonService();
        this.key = new NamespacedKey(plugin, "scout_item");
    }

    private long millis(String path, String fallback) {
        return Durations.parse(pylons.config().getString("pylon.scout." + path, fallback), Duration.ZERO).toMillis();
    }

    long cooldown(String family) {
        synchronized (pylons.state()) {
            return Math.max(0, pylons.state().scoutReadyAt.getOrDefault(PylonService.key(family), 0L) - System.currentTimeMillis());
        }
    }

    /** 정찰하는 동안에만 쓰는 겉날개나 폭죽인지 */
    public boolean locked(ItemStack item) {
        return !ItemUtil.isEmpty(item) && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------ 준비
    void use(Player player, FamilyData family) {
        long wait = cooldown(family.familyName());
        if (wait > 0) {
            pylons.notice().send(player, "scout-cooldown", Var.text("time", GameService.format(wait)));
            return;
        }
        if (flights.containsKey(player.getUniqueId()) || preparing.containsKey(player.getUniqueId())) {
            pylons.notice().send(player, "scout-busy");
            return;
        }
        int seconds = (int) (millis("prepare", "1m") / 1000);
        preparing.put(player.getUniqueId(), seconds);
        pylons.notice().send(darkforest.familyService().online(family), "scout-preparing", Var.text("player", pylons.nameOf(player)), Var.text("time", GameService.format(seconds * 1000L)));
        countdown(player, seconds);
    }

    private void countdown(Player player, int left) {
        if (!preparing.containsKey(player.getUniqueId())) return;
        if (left <= 0) {
            preparing.remove(player.getUniqueId());
            launch(player);
            return;
        }
        if (pylons.notice().actionbar() || left % 30 == 0 || left == 10 || left <= 3) pylons.notice().send(player, "scout-countdown", Var.text("time", left));
        Scheduler.runEntityLater(plugin, player, () -> countdown(player, left - 1), 20L);
    }

    // ------------------------------------------------------------ 이륙
    private void launch(Player player) {
        FamilyData family = darkforest.familyService().familyOf(player.getUniqueId());
        if (family == null || player.isDead() || !pylons.enabled()) return;
        Location at = player.getLocation();
        if (player.isInsideVehicle() || pylons.config().getBoolean("pylon.scout.require-open-sky", true)
                && player.getWorld().getHighestBlockYAt(at, HeightMap.MOTION_BLOCKING) >= at.getY()) {
            pylons.notice().send(player, "scout-no-sky");
            return;
        }
        long cooldown = (long) (millis("cooldown", "3h") * (1 - Math.clamp(pylons.upgrades().number(family.familyName(), "scout-cooldown-discount"), 0, 90) / 100));
        ItemStack chest = player.getInventory().getChestplate();
        synchronized (pylons.state()) {
            pylons.state().scoutReadyAt.put(PylonService.key(family.familyName()), System.currentTimeMillis() + cooldown);
            pylons.state().scoutChests.put(player.getUniqueId().toString(), ItemUtil.isEmpty(chest) ? ""
                    : Base64.getEncoder().encodeToString(darkforest.platform().serialize(chest)));
        }
        pylons.save();
        player.getInventory().setChestplate(SnowItem.of(Material.ELYTRA).name(pylons.config().getString("pylon.scout.elytra-name", "<#8fd0ff>정찰용 겉날개"))
                .unbreakable().data(key, PersistentDataType.BYTE, (byte) 1).build());
        int rockets = Math.clamp(pylons.config().getInt("pylon.scout.rockets", 32) + (int) pylons.upgrades().number(family.familyName(), "scout-rockets"), 0, 640);
        int power = Math.clamp(pylons.config().getInt("pylon.scout.rocket-power", 2), 1, 3);
        for (int left = rockets; left > 0; left -= 64) {
            player.getInventory().addItem(SnowItem.of(Material.FIREWORK_ROCKET).amount(Math.min(64, left)).firework(power).data(key, PersistentDataType.BYTE, (byte) 1).build());
        }

        Flight flight = new Flight();
        flights.put(player.getUniqueId(), flight);
        double radius = pylons.config().getDouble("pylon.scout.radius", 10);
        boolean tower = pylons.config().getBoolean("pylon.scout.stack", true);
        Entity seat = player;
        for (Entity nearby : player.getNearbyEntities(radius, radius, radius)) {
            if (!(nearby instanceof Player member) || member.isDead() || member.isInsideVehicle() || member.getLocation().distanceSquared(at) > radius * radius) continue;
            FamilyData other = darkforest.familyService().familyOf(member.getUniqueId());
            if (other == null || !other.familyName().equalsIgnoreCase(family.familyName())) continue;
            if (!seat.addPassenger(member)) continue;
            flight.passengers.add(member);
            if (tower) seat = member;
        }
        pylons.notice().send(darkforest.familyService().online(family), "scout-launched", Var.text("player", pylons.nameOf(player)), Var.text("count", flight.passengers.size()));
        player.setVelocity(new Vector(0, Math.clamp(pylons.config().getDouble("pylon.scout.launch-power", 2.4), 0.5, 3.9), 0));
        Scheduler.runEntityLater(plugin, player, () -> {
            if (flights.get(player.getUniqueId()) != flight) return;
            player.setGliding(true);
            watch(player, flight);
        }, Math.max(5, pylons.config().getLong("pylon.scout.glide-delay-ticks", 20)));
    }

    private void watch(Player player, Flight flight) {
        if (flight.finished) return;
        long flying = System.currentTimeMillis() - flight.started;
        if (player.isOnGround() || player.isInWater() || flying > Math.max(5000, millis("max-duration", "10m"))) {
            finish(player);
            return;
        }
        Scheduler.runEntityLater(plugin, player, () -> watch(player, flight), 5L);
    }

    // ------------------------------------------------------------ 종료
    /** 태운 사람을 내리고 흉갑을 돌려줌 */
    private void finish(Player player) {
        land(player);
        restore(player);
        pylons.notice().send(player, "scout-finished");
    }

    private void land(Player player) {
        Flight flight = flights.remove(player.getUniqueId());
        if (flight == null) return;
        flight.finished = true;
        player.setGliding(false);
        safe(player);
        for (Player passenger : flight.passengers) {
            Scheduler.runOwned(plugin, passenger, () -> {
                passenger.leaveVehicle();
                safe(passenger);
            });
        }
    }

    private void safe(Player player) {
        player.setFallDistance(0);
        noFall.put(player.getUniqueId(), System.currentTimeMillis() + 15_000L);
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 200, 0, true, false, true));
    }

    private ItemStack savedChest(UUID id) {
        String saved;
        synchronized (pylons.state()) {
            saved = pylons.state().scoutChests.remove(id.toString());
        }
        if (saved == null) return null;
        pylons.save();
        if (saved.isEmpty()) return null;
        try {
            return darkforest.platform().deserialize(Base64.getDecoder().decode(saved));
        } catch (Exception e) {
            plugin.getLogger().severe("정찰 전에 입던 흉갑을 읽지 못했습니다 (" + id + "): " + e.getMessage());
            return null;
        }
    }

    /** 겉날개를 입고 있을 때만 저장한 흉갑을 되돌림. 아니면 저장한 뒤에 플레이어 데이터가 되돌아간 것이므로 버려야 복사되지 않음 */
    private void restore(Player player) {
        ItemStack chest = savedChest(player.getUniqueId());
        if (locked(player.getInventory().getChestplate())) player.getInventory().setChestplate(chest);
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) if (locked(contents[slot])) player.getInventory().setItem(slot, null);
        if (locked(player.getItemOnCursor())) player.setItemOnCursor(null);
    }

    public void shutdown() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (!flights.containsKey(player.getUniqueId())) continue;
            land(player);
            restore(player);
        }
    }

    // ------------------------------------------------------------ 이벤트
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!pylons.config().getBoolean("pylon.scout.lock-passengers", true) || !(event.getEntity() instanceof Player passenger) || !passenger.isOnline() || passenger.isDead()) return;
        for (Flight flight : flights.values()) if (!flight.finished && flight.passengers.contains(passenger)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL && event.getCause() != EntityDamageEvent.DamageCause.FLY_INTO_WALL) return;
        Long until = noFall.get(player.getUniqueId());
        boolean passenger = flights.values().stream().anyMatch(flight -> flight.passengers.contains(player));
        if (passenger || flights.containsKey(player.getUniqueId()) || (until != null && until > System.currentTimeMillis())) event.setCancelled(true);
        else if (until != null) noFall.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ItemStack swapped = event.getClick() == ClickType.NUMBER_KEY ? event.getWhoClicked().getInventory().getItem(event.getHotbarButton()) : null;
        ItemStack current = event.getCurrentItem();
        // 겉날개는 벗을 수 없고, 폭죽은 인벤토리 안에서만 옮길 수 있음
        boolean elytra = locked(current) && current.getType() == Material.ELYTRA;
        boolean outside = event.getView().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING
                && (locked(current) || locked(event.getCursor()) || locked(swapped));
        if (elytra || outside) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (locked(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    /** 흉갑을 우클릭해 겉날개와 바꾸는 것을 막음 */
    @EventHandler
    public void onSwap(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (event.getAction().name().startsWith("RIGHT") && item != null && locked(event.getPlayer().getInventory().getChestplate())
                && item.getType().getEquipmentSlot() == org.bukkit.inventory.EquipmentSlot.CHEST) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        preparing.remove(player.getUniqueId());
        for (Flight flight : flights.values()) flight.passengers.remove(player);
        if (!flights.containsKey(player.getUniqueId())) return;
        land(player);
        if (event.getKeepInventory()) {
            restore(player);
            return;
        }
        ItemStack chest = savedChest(player.getUniqueId());
        event.getDrops().removeIf(this::locked);
        if (chest != null) event.getDrops().add(chest);
    }

    /** 아바타가 인벤토리를 저장하기 전에 되돌림 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        preparing.remove(player.getUniqueId());
        for (Flight flight : flights.values()) flight.passengers.remove(player);
        if (!flights.containsKey(player.getUniqueId())) return;
        land(player);
        restore(player);
    }

    /** 비행 중에 서버가 강제로 꺼졌던 경우 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        boolean saved;
        synchronized (pylons.state()) {
            saved = pylons.state().scoutChests.containsKey(event.getPlayer().getUniqueId().toString());
        }
        if (saved) restore(event.getPlayer());
    }
}
