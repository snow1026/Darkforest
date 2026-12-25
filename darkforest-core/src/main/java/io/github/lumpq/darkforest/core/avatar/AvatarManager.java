package io.github.lumpq.darkforest.core.avatar;

import com.destroystokyo.paper.profile.PlayerProfile;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerTextures;

import java.net.URI;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 아바타의 생성·복구·저장을 담당합니다. 모든 메서드는 메인 스레드에서 호출합니다(isBroken 제외).
 * <p>
 * 안정성 원칙
 *  - 저장 파일이 원본입니다. 엔티티는 persistent=false 라서 월드에 남지 않고(중복 방지),
 *    사라지면 감시 작업이 다시 만듭니다.
 *  - GUI 가 열려 있으면 GUI 가 최신이므로, 데이터를 읽기 전에 항상 flush 합니다.
 */
public final class AvatarManager {
    private static final class Live {
        Mannequin body;
        final List<Entity> hitboxes = new java.util.concurrent.CopyOnWriteArrayList<>();
        AvatarMenu menu;
        World ticketWorld;
        int chunkX, chunkZ;
    }

    private final JavaPlugin plugin;
    private final AuthService auth;
    private final AvatarStore store;
    private final NamespacedKey ownerKey;
    private final Map<UUID, AvatarData> records = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Live> live = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<PlayerProfile>> skinProfiles = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> skinRetryAfter = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Integer> skinFailures = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Scheduler.TaskHandle> saveTasks = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> saveVersions = new java.util.concurrent.ConcurrentHashMap<>();
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Darkforest-AvatarStore");
        thread.setDaemon(true);
        return thread;
    });
    private final Set<UUID> pendingKill = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<UUID> pendingSync = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Set<UUID> spawnWarned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** 퇴장 시 다른 처리가 체력 보정을 없애기 전에 기록: {health, maxHealth} */
    private final Map<UUID, double[]> quitHealth = new java.util.concurrent.ConcurrentHashMap<>();
    private AvatarSettings settings;
    private Scheduler.TaskHandle task;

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
        for (Scheduler.TaskHandle pending : saveTasks.values()) pending.cancel();
        saveTasks.clear();
        saveVersions.clear();
        saveExecutor.shutdown();
        boolean interrupted = false;
        while (!saveExecutor.isTerminated()) {
            try {
                saveExecutor.awaitTermination(1, TimeUnit.SECONDS);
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
    void restore(Player player) {
        UUID owner = player.getUniqueId();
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
            TextUtil.teleport(player, new Location(world, data.x, data.y, data.z, data.yaw, 0));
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
        GameRule<Boolean> keepInventory = DarkforestImpl.get().bridge().registries().gameRule(
                "minecraft:keep_inventory", "KEEP_INVENTORY", "KEEP_INVENTORY", Boolean.class);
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
        Scheduler.TaskHandle pending = saveTasks.remove(owner);
        if (pending != null) pending.cancel();
        saveVersions.merge(owner, 1L, Long::sum);
        waitForQueuedSaves(() -> store.delete(owner), owner);
        saveVersions.remove(owner);
    }

    private boolean saveDurably(AvatarData data) {
        UUID owner = data.owner();
        Scheduler.TaskHandle pending = saveTasks.remove(owner);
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
                        () -> Scheduler.runGlobal(plugin, update));
            } else Scheduler.runGlobal(plugin, update);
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

        CompletableFuture<PlayerProfile> profileFuture = skinProfile(data);
        if (!profileFuture.isDone()) return;
        PlayerProfile profile;
        try {
            profile = profileFuture.join();
        } catch (RuntimeException e) {
            if (spawnWarned.add(owner)) {
                plugin.getLogger().warning("아바타 스킨 프로필을 가져오지 못했습니다 (" + data.name + "): " + e.getMessage());
            }
            return;
        }
        if (!hasSkin(profile)) {
            if (spawnWarned.add(owner)) {
                plugin.getLogger().warning("아바타 스킨을 확인할 수 없어 마네킹을 생성하지 못했습니다: " + data.name);
            }
            return;
        }

        Mannequin body = world.spawn(loc, Mannequin.class, mannequin -> configure(mannequin, data, profile));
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
        Scheduler.TaskHandle task = Scheduler.runGlobalLater(plugin, () -> {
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

    private void captureSkin(Player player, AvatarData data) {
        PlayerTextures textures = player.getPlayerProfile().getTextures();
        if (textures.getSkin() == null) return;
        data.skinUrl = textures.getSkin().toExternalForm();
        data.skinModel = textures.getSkinModel().name();
        data.capeUrl = textures.getCape() == null ? null : textures.getCape().toExternalForm();
    }

    private CompletableFuture<PlayerProfile> skinProfile(AvatarData data) {
        UUID owner = data.owner();
        CompletableFuture<PlayerProfile> cached = skinProfiles.get(owner);
        if (cached != null) return cached;
        if (skinRetryAfter.getOrDefault(owner, 0L) > System.currentTimeMillis()) {
            return CompletableFuture.completedFuture(null);
        }

        CompletableFuture<PlayerProfile> created;
        PlayerProfile stored = savedSkinProfile(data);
        if (stored != null) {
            created = CompletableFuture.completedFuture(stored);
        } else {
            PlayerProfile profile = Bukkit.getOfflinePlayer(owner).getPlayerProfile();
            if (hasSkin(profile)) {
                created = CompletableFuture.completedFuture(profile);
            } else {
                created = profile.update().thenCompose(updated -> {
                    if (hasSkin(updated)) return CompletableFuture.completedFuture(updated);
                    String name = data.profileName == null || data.profileName.isBlank() ? data.name : data.profileName;
                    return Bukkit.createProfile(name).update();
                }).thenApply(updated -> hasSkin(updated) ? updated : null);
            }
        }
        CompletableFuture<PlayerProfile> raced = skinProfiles.putIfAbsent(owner, created);
        if (raced != null) return raced;
        created.whenComplete((profile, error) -> {
            if (error != null || !hasSkin(profile)) {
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

    private static PlayerProfile savedSkinProfile(AvatarData data) {
        if (data.skinUrl == null || data.skinUrl.isBlank()) return null;
        try {
            PlayerProfile profile = Bukkit.createProfile(data.owner(), data.profileName == null || data.profileName.isBlank() ? data.name : data.profileName);
            PlayerTextures textures = profile.getTextures();
            PlayerTextures.SkinModel model;
            try {
                model = PlayerTextures.SkinModel.valueOf(data.skinModel);
            } catch (IllegalArgumentException | NullPointerException ignored) {
                model = PlayerTextures.SkinModel.CLASSIC;
            }
            textures.setSkin(URI.create(data.skinUrl).toURL(), model);
            if (data.capeUrl != null && !data.capeUrl.isBlank()) {
                textures.setCape(URI.create(data.capeUrl).toURL());
            }
            profile.setTextures(textures);
            return profile;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean hasSkin(PlayerProfile profile) {
        return profile != null && profile.getTextures().getSkin() != null;
    }

    private void configure(Mannequin body, AvatarData data, PlayerProfile profile) {
        mark(body, data.owner());
        DarkforestImpl.get().bridge().avatars().setProfile(body, profile);
        DarkforestImpl.get().bridge().avatars().setPose(body, settings.pose().name());
        body.setImmovable(settings.immovable());
        body.setMainHand(data.leftHanded ? MainHand.LEFT : MainHand.RIGHT);
        TextUtil.customName(body, Component.text(data.name));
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
            Scheduler.runGlobal(plugin, () -> {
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
                    TextUtil.teleport(hitbox, target);
                }
            });
        }
    }

    private void mark(Entity entity, UUID owner) {
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.toString());
    }

    /** 우리가 관리 중인 아바타/히트박스면 주인 UUID, 아니면 null */
    UUID ownerOf(Entity entity) {
        String value = entity.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        if (value == null) return null;
        UUID owner = UUID.fromString(value);
        Live entry = live.get(owner);
        if (entry == null) return null;
        return entity.equals(entry.body) || entry.hitboxes.contains(entity) ? owner : null;
    }

    Mannequin body(UUID owner) {
        Live entry = live.get(owner);
        return entry == null || entry.body == null || !entry.body.isValid() ? null : entry.body;
    }

    // ------------------------------------------------------------ 사망 / 토템
    void onBodyDeath(UUID owner, Location loc) {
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

        if (settings.deathBroadcast() != null && !settings.deathBroadcast().isEmpty()) {
            TextUtil.broadcast(plugin, MiniMessage.miniMessage().deserialize(
                    settings.deathBroadcast().replace("{name}", data.name)));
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
    void open(Player viewer, UUID owner) {
        AvatarData data = records.get(owner);
        Live entry = live.get(owner);
        if (!settings.gui() || data == null || entry == null || data.dead || data.displayOnly
                || viewer.getUniqueId().equals(owner)) return;
        if (viewer.getOpenInventory().getTopInventory().getHolder() instanceof AvatarMenu) return;
        synchronized (entry) {
            if (entry.menu != null && !entry.menu.viewer.equals(viewer.getUniqueId())) {
                TextUtil.actionBar(viewer, Component.text("다른 플레이어가 이 아바타 인벤토리를 편집 중입니다."));
                return;
            }
            if (entry.menu == null) entry.menu = new AvatarMenu(data, settings, viewer.getUniqueId());
            viewer.openInventory(entry.menu.inventory);
        }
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

    @SuppressWarnings("unused")
    void saveViewer(Player viewer) {
        if (!plugin.isEnabled()) return;
        Scheduler.runEntity(plugin, viewer, () -> { if (viewer.isOnline()) viewer.saveData(); });
    }

    private void closeFarViewers(Live entry) {
        if (entry.menu == null || settings.maxDistance() <= 0) return;
        Location at = entry.body.getLocation().clone();
        double limit = settings.maxDistance() * settings.maxDistance();
        AvatarMenu menu = entry.menu;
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
