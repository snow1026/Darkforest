package io.github.lumpq.darkforest.core.avatar;

import java.util.List;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.snowlib.text.SnowText;
import io.github.lumpq.darkforest.core.family.Identity;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.avatar.Avatar;
import io.github.lumpq.darkforest.avatar.event.AvatarDeathEvent;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.platform.Skin;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.GameRules;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.*;

/**
 * 아바타의 생성·복구·저장을 담당합니다. 엔티티를 다루는 작업은 그 엔티티를 소유한 스레드에서 실행합니다.
 * <p>
 * 안정성 원칙
 *  - 저장 파일이 원본입니다. 엔티티는 persistent=false 라서 월드에 남지 않고(중복 방지),
 *    사라지면 감시 작업이 다시 만듭니다.
 *  - GUI 가 열려 있으면 GUI 가 최신이므로, 데이터를 읽기 전에 항상 flush 합니다.
 */
public final class AvatarManager {
    private static final class Live {
        volatile Mannequin body;
        final List<Entity> hitboxes = new java.util.concurrent.CopyOnWriteArrayList<>();
        volatile AvatarMenu menu;
        World ticketWorld;
        int chunkX, chunkZ;
    }

    private final JavaPlugin plugin;
    private final AuthService auth;
    private final AvatarStore store;
    private final NamespacedKey ownerKey;
    private final Map<UUID, AvatarData> records = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Live> live = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Skin>> skinProfiles = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> skinRetryAfter = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Integer> skinFailures = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, SnowTask> saveTasks = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> saveVersions = new java.util.concurrent.ConcurrentHashMap<>();
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Darkforest-AvatarStore");
        thread.setDaemon(true);
        return thread;
    });
    private final Set<UUID> pendingKill = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<UUID> pendingSync = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<UUID> spawnWarned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 주인이 접속하는 중이라 GUI를 열 수 없는 아바타: 해제 시각 */
    private final Map<UUID, Long> joining = new java.util.concurrent.ConcurrentHashMap<>();
    /** 퇴장 시 다른 처리가 체력 보정을 없애기 전에 기록: {health, maxHealth} */
    private final Map<UUID, double[]> quitHealth = new java.util.concurrent.ConcurrentHashMap<>();
    private AvatarSettings settings;
    private SnowTask task;

    public AvatarManager(DarkforestImpl darkforest, AuthService auth) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
        this.store = new AvatarStore(plugin.getDataFolder(), plugin.getLogger());
        this.ownerKey = new NamespacedKey(plugin, "avatar_owner");
    }

    AvatarSettings settings() {
        return settings;
    }

    JavaPlugin plugin() { return plugin; }

    boolean isBroken(UUID uuid) {
        return store.isBroken(uuid);
    }

    // ------------------------------------------------------------ 시작 / 리로드 / 종료
    public void start() {
        settings = AvatarSettings.load(plugin.getConfig());
        records.clear();
        for (AvatarData data : store.loadAll()) {
            UUID owner = data.owner();
            // 서버 리로드로 이미 접속 중이면 플레이어의 실제 인벤토리가 최신
            if (!data.dead && Bukkit.getPlayer(owner) != null) store.delete(owner);
            else records.put(owner, data);
        }
        startTask();
    }

    public void reload() {
        despawnAll();
        stopTask();
        start();
    }

    public void shutdown() {
        stopTask();
        for (SnowTask pending : saveTasks.values()) pending.cancel();
        saveTasks.clear();
        saveVersions.clear();
        saveExecutor.shutdown();
        boolean interrupted = false;
        while (!saveExecutor.isTerminated()) {
            try {
                if (!saveExecutor.awaitTermination(1, TimeUnit.SECONDS)) {
                    saveExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
        despawnAllForShutdown();
        for (AvatarData data : records.values()) {
            try {
                store.save(data);
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().warning("종료 중 아바타 저장에 실패했습니다 (" + data.name + "): " + error.getMessage());
            }
        }
        // 서버 종료 시에는 플러그인이 먼저 꺼지므로 접속 중인 사람을 여기서 저장
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                recordQuit(player);
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().warning("종료 중 아바타 플레이어 정리에 실패했습니다 (" + player.getName() + "): " + error.getMessage());
            }
        }
    }

    private void startTask() {
        task = Scheduler.runGlobalTimer(plugin, this::watch, 1L, 10L);
    }

    private void stopTask() {
        if (task != null) task.cancel();
        task = null;
    }

    private void despawnAll() {
        for (UUID owner : new ArrayList<>(live.keySet())) {
            AvatarData data = records.get(owner);
            closeMenu(owner);
            if (data != null) saveDurably(data);
            despawn(owner);
        }
    }

    private void despawnAllForShutdown() {
        for (UUID owner : new ArrayList<>(live.keySet())) {
            try {
                Live entry = live.get(owner);
                if (entry == null) continue;
                AvatarData data = records.get(owner);
                if (entry.menu != null) {
                    AvatarMenu menu = entry.menu;
                    menu.closed = true;
                    entry.menu = null;
                    if (data != null) menu.copyTo(data);
                    Player viewer = Bukkit.getPlayer(menu.viewer);
                    if (viewer != null && viewer.getOpenInventory().getTopInventory().getHolder() == menu) {
                        viewer.closeInventory();
                        viewer.saveData();
                    }
                }
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().warning("종료 중 아바타 GUI 정리에 실패했습니다 (" + owner + "): " + error.getMessage());
            } finally {
                despawnForShutdown(owner);
            }
        }
    }

    private void despawnForShutdown(UUID owner) {
        Live entry = live.remove(owner);
        if (entry == null) return;
        try {
            releaseTicketForShutdown(entry);
        } catch (RuntimeException | LinkageError error) {
            plugin.getLogger().warning("종료 중 아바타 청크 티켓 정리에 실패했습니다 (" + owner + "): " + error.getMessage());
        }
        for (Entity entity : entry.hitboxes) {
            try {
                if (entity.isValid()) entity.remove();
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().warning("종료 중 아바타 충돌 엔티티 정리에 실패했습니다 (" + owner + "): " + error.getMessage());
            }
        }
        try {
            if (entry.body != null && entry.body.isValid()) entry.body.remove();
        } catch (RuntimeException | LinkageError error) {
            plugin.getLogger().warning("종료 중 아바타 엔티티 정리에 실패했습니다 (" + owner + "): " + error.getMessage());
        }
    }

    private void releaseTicketForShutdown(Live entry) {
        World world = entry.ticketWorld;
        if (world == null) return;
        entry.ticketWorld = null;
        boolean shared = live.values().stream().anyMatch(other -> other.ticketWorld == world
                && other.chunkX == entry.chunkX && other.chunkZ == entry.chunkZ);
        if (!shared) world.removePluginChunkTicket(entry.chunkX, entry.chunkZ, plugin);
    }

    // ------------------------------------------------------------ 퇴장
    void captureHealth(Player player) {
        quitHealth.put(player.getUniqueId(), new double[]{player.getHealth(), maxHealth(player)});
    }

    void recordQuit(Player player) {
        UUID owner = player.getUniqueId();
        double[] health = quitHealth.remove(owner);
        // 접속 시 사망 처리가 끝나기 전에 나감: 기존 기록 유지
        if (pendingKill.remove(owner) || records.containsKey(owner)) return;
        if (!settings.enabled() || settings.skipGamemodes().contains(player.getGameMode().name())) return;
        if (settings.registeredOnly() && auth.store().byUuid(owner) == null) return;
        // 죽어서 접속이 막힌 사람은 내보내기 직전에 부활했더라도 아바타를 남기지 않음
        if (DarkforestImpl.get().gameService() != null && DarkforestImpl.get().gameService().barred(owner)) return;
        boolean dead = player.isDead();
        if (dead && settings.noAvatarIfDead()) return;

        returnLooseItems(player);

        AuthUser user = auth.store().byUuid(owner);
        AvatarData data = new AvatarData();
        data.uuid = owner.toString();
        data.name = user != null ? user.userName() : player.getName();
        data.profileName = user != null ? user.minecraftName() : player.getName();
        Location loc = player.getLocation();
        data.world = Objects.requireNonNull(loc.getWorld()).getName();
        data.x = loc.getX();
        data.y = loc.getY();
        data.z = loc.getZ();
        data.yaw = loc.getYaw();
        data.displayOnly = dead;
        data.maxHealth = health != null ? health[1] : maxHealth(player);
        data.health = dead ? data.maxHealth : health != null ? health[0] : player.getHealth();
        data.leftHanded = player.getMainHand() == MainHand.LEFT;
        captureSkin(player, data);
        PlayerInventory inv = player.getInventory();
        data.heldSlot = inv.getHeldItemSlot();
        if (!dead) {
            for (int i = 0; i < 36; i++) data.stacks[i] = copy(inv.getItem(i));
            data.stacks[AvatarData.HELMET] = copy(inv.getHelmet());
            data.stacks[AvatarData.CHEST] = copy(inv.getChestplate());
            data.stacks[AvatarData.LEGS] = copy(inv.getLeggings());
            data.stacks[AvatarData.BOOTS] = copy(inv.getBoots());
            data.stacks[AvatarData.OFFHAND] = copy(inv.getItemInOffHand());
        }
        // 저장에 실패하면 아바타를 만들지 않음 (바닐라 플레이어 데이터가 그대로 사용됨)
        if (!saveDurably(data)) return;
        records.put(owner, data);
        player.saveData();
    }

    /** 커서와 2x2 조합칸의 아이템을 인벤토리로 돌려놓음 */
    private void returnLooseItems(Player player) {
        List<ItemStack> loose = new ArrayList<>();
        ItemStack cursor = player.getItemOnCursor();
        if (!ItemUtil.isEmpty(cursor)) {
            loose.add(cursor.clone());
            player.setItemOnCursor(null);
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top instanceof org.bukkit.inventory.CraftingInventory crafting
                && top.getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) {
            ItemStack[] matrix = crafting.getMatrix();
            for (ItemStack item : matrix) if (!ItemUtil.isEmpty(item)) loose.add(item.clone());
            crafting.setMatrix(new ItemStack[matrix.length]);
        }
        for (ItemStack item : loose) {
            for (ItemStack left : player.getInventory().addItem(item).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }
    }

    // ------------------------------------------------------------ 접속
    /**
     * 주인이 접속하기 직전에 열려 있는 GUI를 닫습니다. 비동기 로그인 스레드에서 호출합니다.
     *
     * <p>Folia에서는 주인과 구경꾼의 region이 달라, 접속할 때 닫으면 그 순간의 클릭과 겹쳐 아이템이 복사될 수 있습니다.
     */
    void prepareJoin(UUID owner) {
        Live entry = live.get(owner);
        if (entry == null) return;
        joining.put(owner, System.currentTimeMillis() + 30_000L);
        AvatarMenu menu = entry.menu;
        Player viewer = menu == null ? null : Bukkit.getPlayer(menu.viewer);
        if (viewer == null) return;
        CompletableFuture<Void> closed = new CompletableFuture<>();
        Scheduler.runEntity(plugin, viewer, () -> {
            closeMenu(owner);
            closed.complete(null);
        }, () -> closed.complete(null));
        try {
            closed.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            plugin.getLogger().warning("아바타 GUI를 제때 닫지 못했습니다 (" + owner + ")");
        }
    }

    void restore(Player player) {
        UUID owner = player.getUniqueId();
        joining.remove(owner);
        AvatarData data = records.get(owner);
        closeMenu(owner);
        despawn(owner);
        if (data == null) return;   // 아바타 기능을 꺼도 남은 기록은 여기까지 내려와 복구됨

        if (data.displayOnly) {
            forget(owner);
            return;
        }
        applyInventory(player, data);

        World world = Bukkit.getWorld(data.world);
        if (settings.teleportToAvatar() && world != null && data.y >= world.getMinHeight()) {
            Scheduler.teleport(plugin, player, new Location(world, data.x, data.y, data.z, data.yaw, 0));
        }

        if (data.dead && settings.killOnJoin()) {
            pendingKill.add(owner);
            player.saveData();
            Scheduler.runEntity(plugin, player, () -> {
                Player online = Bukkit.getPlayer(owner);
                if (online == null || !pendingKill.remove(owner)) return;
                // REJOIN 모드 + keepInventory 무시: 바닐라는 보관하므로 직접 드롭
                if (!settings.dropOnAvatarDeath() && dropsInventory(online.getWorld())
                        && keepInventoryRule(online.getWorld())) {
                    dropAll(online);
                }
                online.setHealth(0);
                forget(owner);
            });
            return;
        }
        if (!data.dead && settings.syncHealth() && !player.isDead()) applyHealth(player, data.health);
        player.saveData();   // 저장한 뒤에 기록을 지워야 서버가 꺼져도 유실되지 않음
        forget(owner);
    }

    private static boolean keepInventoryRule(World world) {
        GameRule<Boolean> keepInventory = GameRules.find("KEEP_INVENTORY");
        return keepInventory != null && Boolean.TRUE.equals(world.getGameRuleValue(keepInventory));
    }

    /** keepInventory 게임룰을 따라 아바타 아이템을 떨어뜨리지 않아야 하는지 */
    private boolean dropsInventory(World world) {
        return !plugin.getConfig().getBoolean("avatar.death.respect-keep-inventory", true)
                || !keepInventoryRule(world);
    }

    private void dropAll(Player player) {
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack item : player.getInventory().getContents()) {
            if (!ItemUtil.isEmpty(item) && !item.containsEnchantment(Enchantment.VANISHING_CURSE)) {
                drops.add(item.clone());
            }
        }
        player.getInventory().clear();
        player.saveData();   // 먼저 저장하고 드롭 (복사 방지)
        drops.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
    }

    private void forget(UUID owner) {
        records.remove(owner);
        skinProfiles.remove(owner);
        skinRetryAfter.remove(owner);
        skinFailures.remove(owner);
        SnowTask pending = saveTasks.remove(owner);
        if (pending != null) pending.cancel();
        saveVersions.merge(owner, 1L, Long::sum);
        waitForQueuedSaves(() -> store.delete(owner), owner);
        saveVersions.remove(owner);
    }

    private boolean saveDurably(AvatarData data) {
        UUID owner = data.owner();
        SnowTask pending = saveTasks.remove(owner);
        if (pending != null) pending.cancel();
        saveVersions.merge(owner, 1L, Long::sum);
        waitForQueuedSaves(() -> {}, owner);
        return store.save(data);
    }

    private void waitForQueuedSaves(Runnable action, UUID owner) {
        if (saveExecutor.isShutdown()) {
            action.run();
            return;
        }
        Future<?> future = saveExecutor.submit(action);
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    future.get();
                    return;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } catch (java.util.concurrent.ExecutionException e) {
            plugin.getLogger().warning("아바타 저장 작업을 기다리지 못했습니다 (" + owner + "): " + e.getCause());
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private void applyInventory(Player player, AvatarData data) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) inv.setItem(i, data.item(i));
        inv.setHelmet(data.item(AvatarData.HELMET));
        inv.setChestplate(data.item(AvatarData.CHEST));
        inv.setLeggings(data.item(AvatarData.LEGS));
        inv.setBoots(data.item(AvatarData.BOOTS));
        inv.setItemInOffHand(data.item(AvatarData.OFFHAND));
        inv.setHeldItemSlot(Math.clamp(data.heldSlot, 0, 8));
    }

    private void applyHealth(Player player, double stored) {
        if (stored <= 0) return;
        double first = Math.min(stored, maxHealth(player));
        player.setHealth(first);
        if (first >= stored) return;
        // 장비/강화의 최대 체력 보정이 늦게 적용되는 경우 한 번 더
        Scheduler.runEntityLater(plugin, player, () -> {
            if (player.isOnline() && !player.isDead() && player.getHealth() == first) {
                player.setHealth(Math.min(stored, maxHealth(player)));
            }
        }, 20L);
    }

    // ------------------------------------------------------------ 감시 (생성/복구/위치 저장)
    private void watch() {
        for (AvatarData data : new ArrayList<>(records.values())) {
            World world = Bukkit.getWorld(data.world);
            if (world == null) continue;
            Live entry = live.get(data.owner());
            Runnable update = () -> {
                try {
                    update(data);
                } catch (Exception e) {
                    if (spawnWarned.add(data.owner())) {
                        plugin.getLogger().log(java.util.logging.Level.WARNING,
                                "아바타 처리 실패: " + data.name, e);
                    }
                }
            };
            if (entry != null && entry.body != null) {
                Scheduler.runEntity(plugin, entry.body, update,
                        () -> Scheduler.runAt(plugin, new Location(world, data.x, data.y, data.z), update));
            } else Scheduler.runAt(plugin, new Location(world, data.x, data.y, data.z), update);
        }
    }

    private void update(AvatarData data) {
        UUID owner = data.owner();
        boolean show = settings.enabled() && !data.dead && !pendingKill.contains(owner)
                && Bukkit.getPlayer(owner) == null
                && (!settings.registeredOnly() || !settings.despawnUnregistered()
                || auth.store().byUuid(owner) != null);
        if (!show) {
            closeMenu(owner);
            despawn(owner);
            return;
        }
        World world = Bukkit.getWorld(data.world);
        if (world == null) return;
        Live entry = live.get(owner);

        if (entry != null && entry.body != null && entry.body.isValid()) {
            double x = data.x, y = data.y, z = data.z, health = data.health;
            readEntity(data);
            boolean moved = Math.abs(x - data.x) + Math.abs(y - data.y) + Math.abs(z - data.z) > 0.3;
            if (moved || health != data.health) scheduleSave(data);
            if (moved) updateTicket(entry, entry.body.getLocation());
            updateHitboxes(data, entry);
            closeFarViewers(entry);
            return;
        }

        // 생성됐던 엔티티가 사라진 경우 정리. 아직 청크를 기다리는 중이면 티켓을 유지
        if (entry != null && entry.body != null) {
            closeMenu(owner);
            despawn(owner);
            entry = null;
        }
        if (entry == null) entry = new Live();
        Location loc = new Location(world, data.x, data.y, data.z, data.yaw, 0);
        int cx = loc.getBlockX() >> 4, cz = loc.getBlockZ() >> 4;
        live.put(owner, entry);
        if (settings.keepChunkLoaded()) updateTicket(entry, loc);
        // 청크와 엔티티가 모두 준비된 뒤에 생성
        if (!world.isChunkLoaded(cx, cz) || !world.getChunkAt(cx, cz).isEntitiesLoaded()) return;

        CompletableFuture<Skin> profileFuture = skinProfile(data);
        if (!profileFuture.isDone()) return;
        Skin skin;
        try {
            skin = profileFuture.join();
        } catch (RuntimeException e) {
            if (spawnWarned.add(owner)) {
                plugin.getLogger().warning("아바타 스킨 프로필을 가져오지 못했습니다 (" + data.name + "): " + e.getMessage());
            }
            return;
        }
        if (skin == null) {
            if (spawnWarned.add(owner)) {
                plugin.getLogger().warning("아바타 스킨을 확인할 수 없어 마네킹을 생성하지 못했습니다: " + data.name);
            }
            return;
        }

        Mannequin body = world.spawn(loc, Mannequin.class, mannequin -> configure(mannequin, data, skin));
        if (!body.isValid()) {
            if (spawnWarned.add(owner)) {
                plugin.getLogger().warning("아바타 생성이 막혔습니다 (보호 플러그인 확인): " + data.name);
            }
            return;
        }
        spawnWarned.remove(owner);
        entry.body = body;
        spawnHitboxes(data, entry);
    }

    private void scheduleSave(AvatarData data) {
        UUID owner = data.owner();
        if (saveTasks.containsKey(owner)) return;
        long version = saveVersions.merge(owner, 1L, Long::sum);
        SnowTask task = Scheduler.runGlobalLater(plugin, () -> {
            if (!Objects.equals(saveVersions.get(owner), version)) return;
            saveTasks.remove(owner);
            if (saveExecutor.isShutdown()) return;
            AvatarStore.Snapshot snapshot = store.prepare(data);
            try {
                saveExecutor.execute(() -> store.write(snapshot, false));
            } catch (java.util.concurrent.RejectedExecutionException e) {
                plugin.getLogger().warning("아바타 비동기 저장을 예약하지 못했습니다 (" + data.name + "): " + e.getMessage());
            }
        }, 20L);
        saveTasks.put(owner, task);
    }

    private static void captureSkin(Player player, AvatarData data) {
        Skin skin = DarkforestImpl.get().platform().skinOf(player);
        if (skin == null) return;
        data.skinUrl = skin.url();
        data.skinModel = skin.model();
        data.capeUrl = skin.cape();
    }

    private CompletableFuture<Skin> skinProfile(AvatarData data) {
        UUID owner = data.owner();
        CompletableFuture<Skin> cached = skinProfiles.get(owner);
        if (cached != null) return cached;
        if (skinRetryAfter.getOrDefault(owner, 0L) > System.currentTimeMillis()) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<Skin> created = data.skinUrl != null && !data.skinUrl.isBlank()
                ? CompletableFuture.completedFuture(new Skin(data.skinUrl, data.skinModel, data.capeUrl))
                : DarkforestImpl.get().platform().findSkin(owner, profileName(data));
        CompletableFuture<Skin> raced = skinProfiles.putIfAbsent(owner, created);
        if (raced != null) return raced;
        created.whenComplete((skin, error) -> {
            if (error != null || skin == null) {
                skinProfiles.remove(owner, created);
                int failures = skinFailures.merge(owner, 1, Integer::sum);
                long delayMillis = Math.min(300_000L, 15_000L << Math.min(4, failures - 1));
                skinRetryAfter.put(owner, System.currentTimeMillis() + delayMillis);
                String reason = error == null ? "응답에 스킨 프로필이 없습니다." : error.getMessage();
                plugin.getLogger().warning("아바타 스킨 조회에 실패했습니다 (" + data.name + "), "
                        + delayMillis / 1000 + "초 후 재시도합니다: " + reason);
            } else {
                skinFailures.remove(owner);
                skinRetryAfter.remove(owner);
            }
        });
        return created;
    }

    private static String profileName(AvatarData data) {
        return data.profileName == null || data.profileName.isBlank() ? data.name : data.profileName;
    }

    private void configure(Mannequin body, AvatarData data, Skin skin) {
        mark(body, data.owner());
        DarkforestImpl.get().platform().skin(body, data.owner(), profileName(data), skin);
        body.setPose(settings.pose());
        body.setImmovable(settings.immovable());
        body.setMainHand(data.leftHanded ? MainHand.LEFT : MainHand.RIGHT);
        DarkforestImpl.get().platform().entityName(body, Mini.escape(data.name));
        body.setCustomNameVisible(settings.showName());
        body.setGravity(settings.gravity());
        body.setRotation(data.yaw, 0);
        equip(body, data);
        AttributeInstance max = body.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && settings.syncHealth()) max.setBaseValue(Math.max(1, data.maxHealth));
        double limit = maxHealth(body);
        body.setHealth(settings.syncHealth() && data.health > 0 ? Math.min(data.health, limit) : limit);
    }

    private void equip(Mannequin body, AvatarData data) {
        if (!settings.syncEquipment()) return;
        EntityEquipment e = body.getEquipment();
        Objects.requireNonNull(e).setHelmet(data.item(AvatarData.HELMET));
        e.setChestplate(data.item(AvatarData.CHEST));
        e.setLeggings(data.item(AvatarData.LEGS));
        e.setBoots(data.item(AvatarData.BOOTS));
        e.setItemInMainHand(data.item(Math.clamp(data.heldSlot, 0, 8)));
        e.setItemInOffHand(data.item(AvatarData.OFFHAND));
    }


    /** 살아 있는 엔티티의 위치/체력을 데이터에 반영 */
    private void readEntity(AvatarData data) {
        Live entry = live.get(data.owner());
        if (data.dead || entry == null || entry.body == null || !entry.body.isValid()) return;
        Location loc = entry.body.getLocation();
        data.world = Objects.requireNonNull(loc.getWorld()).getName();
        data.x = loc.getX();
        data.y = loc.getY();
        data.z = loc.getZ();
        if (settings.syncHealth() && !entry.body.isDead()) {
            data.health = Math.min(data.maxHealth, entry.body.getHealth());
        }
    }

    private void despawn(UUID owner) {
        Live entry = live.remove(owner);
        if (entry == null) return;
        releaseTicket(entry);
        entry.hitboxes.forEach(entity -> Scheduler.runEntity(plugin, entity, entity::remove));
        if (entry.body != null) Scheduler.runEntity(plugin, entry.body, () -> {
            if (!entry.body.isDead()) entry.body.remove();
        });
    }

    // ------------------------------------------------------------ 청크 티켓
    private void updateTicket(Live entry, Location loc) {
        if (!settings.keepChunkLoaded()) return;
        int cx = loc.getBlockX() >> 4, cz = loc.getBlockZ() >> 4;
        if (entry.ticketWorld == loc.getWorld() && entry.chunkX == cx && entry.chunkZ == cz) return;
        releaseTicket(entry);
        Objects.requireNonNull(loc.getWorld()).addPluginChunkTicket(cx, cz, plugin);
        entry.ticketWorld = loc.getWorld();
        entry.chunkX = cx;
        entry.chunkZ = cz;
    }

    private void releaseTicket(Live entry) {
        if (entry.ticketWorld == null) return;
        World world = entry.ticketWorld;
        entry.ticketWorld = null;
        // 티켓은 플러그인당 하나이므로, 같은 청크를 쓰는 아바타가 없을 때만 해제
        boolean shared = live.values().stream().anyMatch(o -> o != entry && o.ticketWorld == world
                && o.chunkX == entry.chunkX && o.chunkZ == entry.chunkZ);
        if (!shared) {
            Scheduler.runGlobal(plugin, () -> world.removePluginChunkTicket(entry.chunkX, entry.chunkZ, plugin));
        }
    }

    // ------------------------------------------------------------ 히트박스
    private boolean skipsHitbox() {
        return !settings.hitbox() || !settings.hitboxPoses().contains(settings.pose());
    }

    /** SLEEPING 은 발 위치에서 머리 방향(-cos yaw, 0, sin yaw)으로 눕습니다. */
    private List<Location> hitboxLocations(AvatarData data) {
        List<Location> result = new ArrayList<>();
        World world = Bukkit.getWorld(data.world);
        if (settings.pose() != org.bukkit.entity.Pose.SLEEPING) {
            result.add(new Location(world, data.x, data.y, data.z));
            return result;
        }
        double rad = Math.toRadians(data.yaw);
        for (int i = 0; i < settings.segments(); i++) {
            double d = settings.length() * (i + 0.5) / settings.segments();
            result.add(new Location(world, data.x - Math.cos(rad) * d, data.y, data.z + Math.sin(rad) * d));
        }
        return result;
    }

    private void spawnHitboxes(AvatarData data, Live entry) {
        if (skipsHitbox()) return;
        for (Location loc : hitboxLocations(data)) {
            World world = loc.getWorld();
            Scheduler.runAt(plugin, loc, () -> {
                if (live.get(data.owner()) != entry) return;   // 그사이 사라진 아바타
                if (!Objects.requireNonNull(world).isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
                Entity box;
                if (settings.slimeHitbox() && world.getDifficulty() != Difficulty.PEACEFUL) {
                    box = world.spawn(loc, Slime.class, s -> {
                        mark(s, data.owner());
                        s.setSize(Math.max(1, (int) Math.round(settings.width() / 0.52)));
                        s.setAI(false);
                        s.setInvisible(true);
                        s.setSilent(true);
                        s.setCollidable(false);
                        s.setGravity(false);
                    });
                } else {
                    box = world.spawn(loc, Interaction.class, i -> {
                        mark(i, data.owner());
                        i.setInteractionWidth((float) settings.width());
                        i.setInteractionHeight((float) settings.height());
                        i.setResponsive(true);
                    });
                }
                if (box.isValid()) entry.hitboxes.add(box);
            });
        }
    }

    private void updateHitboxes(AvatarData data, Live entry) {
        if (skipsHitbox()) return;
        List<Location> targets = hitboxLocations(data);
        if (entry.hitboxes.size() != targets.size() || entry.hitboxes.stream().anyMatch(e -> !e.isValid())) {
            entry.hitboxes.forEach(entity -> Scheduler.runEntity(plugin, entity, entity::remove));
            entry.hitboxes.clear();
            spawnHitboxes(data, entry);
            return;
        }
        for (int i = 0; i < targets.size(); i++) {
            Entity hitbox = entry.hitboxes.get(i);
            Location target = targets.get(i);
            Scheduler.runEntity(plugin, hitbox, () -> {
                if (hitbox.isValid() && hitbox.getLocation().distanceSquared(target) > 0.01) {
                    Scheduler.teleport(plugin, hitbox, target);
                }
            });
        }
    }

    private void mark(Entity entity, UUID owner) {
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
    }

    /** 우리가 관리 중인 아바타/히트박스면 주인 UUID, 아니면 null */
    public UUID ownerOf(Entity entity) {
        String value = entity.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (value == null) return null;
        UUID owner = UUID.fromString(value);
        Live entry = live.get(owner);
        if (entry == null) return null;
        return entity.equals(entry.body) || entry.hitboxes.contains(entity) ? owner : null;
    }

    List<Avatar> views() { return records.values().stream().map(AvatarManager::view).toList(); }

    Avatar view(UUID owner) {
        AvatarData data = records.get(owner);
        return data == null ? null : view(data);
    }

    private static Avatar view(AvatarData data) {
        return new Avatar(data.owner(), data.name, new Location(Bukkit.getWorld(data.world), data.x, data.y, data.z, data.yaw, 0),
                data.health, data.maxHealth, data.dead);
    }

    Mannequin body(UUID owner) {
        Live entry = live.get(owner);
        return entry == null || entry.body == null || !entry.body.isValid() ? null : entry.body;
    }

    // ------------------------------------------------------------ 사망 / 토템
    void onBodyDeath(UUID owner, Location loc, Player killer) {
        AvatarData data = records.get(owner);
        if (data == null || data.dead) return;
        closeMenu(owner);
        data.dead = true;
        data.health = 0;
        data.world = Objects.requireNonNull(loc.getWorld()).getName();
        data.x = loc.getX();
        data.y = loc.getY();
        data.z = loc.getZ();

        List<ItemStack> drops = new ArrayList<>();
        if (settings.dropOnAvatarDeath() && !data.displayOnly && dropsInventory(loc.getWorld())) {
            for (int i = 0; i < AvatarData.SIZE; i++) {
                ItemStack item = data.item(i);
                if (item != null && !item.containsEnchantment(Enchantment.VANISHING_CURSE)) drops.add(item);
            }
            ItemStack[] backup = data.stacks;
            data.stacks = new ItemStack[AvatarData.SIZE];
            // 먼저 저장하고 떨어뜨림 (아이템 복사 방지). 저장 실패 시 접속할 때까지 보관
            if (!saveDurably(data)) {
                data.stacks = backup;
                drops.clear();
            }
        } else {
            saveDurably(data);
        }
        drops.forEach(item -> Objects.requireNonNull(loc.getWorld()).dropItemNaturally(loc, item));

        Bukkit.getPluginManager().callEvent(new AvatarDeathEvent(view(data), killer));

        if (settings.deathBroadcast() != null && !settings.deathBroadcast().isEmpty()) {
            TextUtil.broadcast(plugin, Mini.mm(
                    settings.deathBroadcast().replace("{name}", Mini.escape(data.name))));
        }
        Live entry = live.remove(owner);
        if (entry != null) {
            releaseTicket(entry);
            entry.hitboxes.forEach(entity -> Scheduler.runEntity(plugin, entity, entity::remove));
        }
    }

    /** 아바타가 불사의 토템을 사용하면 저장 데이터에서도 1개 차감 */
    void consumeTotem(UUID owner, boolean offhand) {
        AvatarData data = records.get(owner);
        if (data == null) return;
        closeMenu(owner);
        int index = offhand ? AvatarData.OFFHAND : Math.clamp(data.heldSlot, 0, 8);
        ItemStack item = data.item(index);
        if (item == null) return;
        item.setAmount(item.getAmount() - 1);
        data.stacks[index] = ItemUtil.isEmpty(item) ? null : item;
        saveDurably(data);
        // 토템 처리가 끝난 다음 틱에 장비를 다시 맞춤
        Mannequin body = body(owner);
        if (body == null) return;
        Scheduler.runEntity(plugin, body, () -> {
            if (body.isValid()) equip(body, data);
        });
    }

    // ------------------------------------------------------------ GUI
    /** players.yml 의 avatar.gui.messages */
    String message(String key, String fallback) { return plugin.getConfig().getString("avatar.gui.messages." + key, fallback); }

    void open(Player viewer, UUID owner) {
        AvatarData data = records.get(owner);
        Live entry = live.get(owner);
        if (!settings.gui() || data == null || entry == null || data.dead || data.displayOnly
                || viewer.getUniqueId().equals(owner)) return;
        if (viewer.getOpenInventory().getTopInventory().getHolder() instanceof AvatarMenu) return;
        if (joining.getOrDefault(owner, 0L) > System.currentTimeMillis()) return;
        synchronized (entry) {
            if (entry.menu != null && !entry.menu.viewer.equals(viewer.getUniqueId())) {
                TextUtil.actionBar(viewer, message("busy", "다른 플레이어가 이 아바타 인벤토리를 편집 중입니다."));
                return;
            }
            String title = Mini.mm(plugin.getConfig().getString("avatar.gui.title", "<name> 의 인벤토리"), Var.text("name", data.name));
            boolean show = plugin.getConfig().getBoolean("avatar.gui.design.show-title", true);
            String board = !plugin.getConfig().getBoolean("avatar.gui.design.enable", true) ? null : DarkforestImpl.get().textures()
                    .title(viewer, plugin.getConfig().getString("avatar.gui.design.name", "gui/avatar"), AvatarMenu.SIZE / 9, List.of(), "", show ? title : "");
            if (entry.menu == null) {
                entry.menu = new AvatarMenu(data, settings, viewer.getUniqueId(), title, board != null);
                if (settings.showHead()) leaderHead(entry.menu, data, viewer);
            }
            viewer.openInventory(entry.menu.inventory);
            if (board != null) try {
                viewer.getOpenInventory().setTitle(SnowText.of(board).legacy());
            } catch (RuntimeException e) {
                plugin.getLogger().fine("아바타 창 배경을 적용하지 못했습니다: " + e.getMessage());
            }
        }
    }

    /** 머리를 지금 리더의 스킨으로 바꿈. 바로 알 수 없으면 아바타 본체와 같은 스킨을 보여 주다가 찾은 뒤에 바꿈 */
    private void leaderHead(AvatarMenu menu, AvatarData data, Player viewer) {
        FamilyService families = DarkforestImpl.get().familyService();
        Identity leader = families == null ? null : families.skinLeader(families.identity(data.owner()));
        if (leader == null) return;
        Player online = Bukkit.getPlayer(leader.uniqueId());
        Skin worn = online == null ? null : DarkforestImpl.get().platform().skinOf(online);
        AvatarData left = records.get(leader.uniqueId());
        String known = worn != null ? worn.url() : left == null ? null : left.skinUrl;
        if (known != null && !known.isBlank()) {
            menu.head(data, known);
            return;
        }
        DarkforestImpl.get().platform().findSkin(leader.uniqueId(), leader.minecraftName()).thenAccept(found -> {
            if (found != null) Scheduler.runEntity(plugin, viewer, () -> { if (!menu.closed) menu.head(data, found.url()); });
        }).exceptionally(error -> null); // 찾지 못하면 본체와 같은 스킨 그대로
    }

    /** GUI 변경을 다음 틱에 저장하고 아바타 장비에 반영 */
    void scheduleSync(UUID owner, Player viewer) {
        if (!pendingSync.add(owner)) return;
        Scheduler.runEntityLater(plugin, viewer, () -> {
            pendingSync.remove(owner);
            sync(owner, viewer);
        }, 1L);
    }

    void sync(UUID owner, Player viewer) {
        AvatarData data = records.get(owner);
        Live entry = live.get(owner);
        if (data == null || entry == null || entry.menu == null || entry.menu.closed
                || !entry.menu.viewer.equals(viewer.getUniqueId())) return;
        entry.menu.copyTo(data);
        scheduleSave(data);
        Mannequin body = entry.body;
        if (body != null) Scheduler.runEntity(plugin, body, () -> { if (body.isValid()) equip(body, data); });
    }

    void closeViewer(UUID owner, AvatarMenu menu, Player viewer) {
        AvatarData data = records.get(owner);
        Live entry = live.get(owner);
        if (data != null && entry != null && entry.menu == menu && menu.viewer.equals(viewer.getUniqueId())) {
            pendingSync.remove(owner);
            menu.copyTo(data);
            scheduleSave(data);
            menu.closed = true;
            entry.menu = null;
            Mannequin body = entry.body;
            if (body != null) Scheduler.runEntity(plugin, body, () -> { if (body.isValid()) equip(body, data); });
        }
        viewer.saveData();
    }

    /**
     * GUI를 닫습니다. 호출한 쪽이 바로 데이터를 읽거나 비우므로 GUI 내용은 여기서 즉시 반영합니다.
     * 나중에 반영하면 이미 떨어뜨렸거나 소모한 아이템이 데이터에 되살아나 복사됩니다.
     */
    private void closeMenu(UUID owner) {
        Live entry = live.get(owner);
        if (entry == null || entry.menu == null) return;
        AvatarMenu menu = entry.menu;
        menu.closed = true;   // 이후 클릭은 모두 취소됨
        entry.menu = null;
        pendingSync.remove(owner);
        AvatarData data = records.get(owner);
        if (data != null) {
            menu.copyTo(data);
            scheduleSave(data);
        }
        Player viewer = Bukkit.getPlayer(menu.viewer);
        if (viewer != null) Scheduler.runEntity(plugin, viewer, () -> {
            if (viewer.getOpenInventory().getTopInventory().getHolder() != menu) return;
            viewer.closeInventory();
            viewer.saveData();
        });
    }

    private void closeFarViewers(Live entry) {
        double reach = settings.maxDistance();
        // Folia: 멀어지면 다른 region이 되어 클릭과 저장이 겹칠 수 있으므로 제한이 없어도 가까이 있어야 함
        if (Snow.get().platform().isFolia() && (reach <= 0 || reach > 32)) reach = 32;
        AvatarMenu menu = entry.menu;
        if (menu == null || reach <= 0) return;
        Location at = entry.body.getLocation().clone();
        double limit = reach * reach;
        Player viewer = Bukkit.getPlayer(menu.viewer);
        if (viewer != null) Scheduler.runEntity(plugin, viewer, () -> {
            if (viewer.getOpenInventory().getTopInventory().getHolder() == menu
                    && (!Objects.equals(viewer.getWorld(), at.getWorld())
                    || viewer.getLocation().distanceSquared(at) > limit)) viewer.closeInventory();
        });
    }

    private static ItemStack copy(ItemStack item) {
        return ItemUtil.isEmpty(item) ? null : item.clone();
    }

    private static double maxHealth(org.bukkit.entity.LivingEntity entity) {
        AttributeInstance max = entity.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20 : max.getValue();
    }
}
