package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 룬 때문에 걸린 상태를 기억하고, 그 엔티티의 머리 위에 아이콘으로 보여 줌. 자기 것은 HUD가 보여 줌 */
public final class RuneBadges {
    /** 몸에 나쁜 상태 */
    private static final List<String> HARMFUL = List.of("burn", "chill", "freeze", "venom", "crack", "root", "soaked", "marked", "lit", "weight", "hollow",
            "shattered", "sapped", "weakened", "stasis", "warped", "charmed", "unlucky", "sealed");

    /** @param count 겹 수. 겹치지 않는 상태면 0 */
    public record Badge(String id, long until, int count) {
        public boolean harmful() { return HARMFUL.contains(id); }
    }

    /** 머리 위에 띄운 아이콘들 */
    private static final class Overhead {
        final List<ItemDisplay> parts = new ArrayList<>();
        String shown = "";
        int age;
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final RuneService runes;
    private final Map<UUID, Map<String, Badge>> badges = new ConcurrentHashMap<>();
    private final Map<UUID, LivingEntity> owners = new ConcurrentHashMap<>();
    private final Map<UUID, Overhead> overheads = new ConcurrentHashMap<>();
    private final Map<String, ItemStack> icons = new ConcurrentHashMap<>();

    RuneBadges(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.runes = runes;
    }

    void put(LivingEntity entity, String id, long millis, int count) {
        if (millis <= 0) return;
        owners.put(entity.getUniqueId(), entity);
        badges.computeIfAbsent(entity.getUniqueId(), ignored -> new ConcurrentHashMap<>()).put(id, new Badge(id, System.currentTimeMillis() + millis, count));
    }

    void remove(UUID entity, String id) {
        Map<String, Badge> own = badges.get(entity);
        if (own != null) own.remove(id);
    }

    void clear(UUID entity) { badges.remove(entity); }

    /** 지금 걸린 상태. 나쁜 것부터 */
    public List<Badge> of(UUID entity) {
        Map<String, Badge> own = badges.get(entity);
        if (own == null) return List.of();
        long now = System.currentTimeMillis();
        own.values().removeIf(badge -> badge.until() < now);
        return own.values().stream().sorted(Comparator.comparing((Badge badge) -> !badge.harmful()).thenComparing(Badge::id)).toList();
    }

    // ------------------------------------------------------------ 머리 위
    private ConfigurationSection config() { return runes.config().getConfigurationSection("combat.overhead"); }

    /** 2틱마다 호출 */
    public void tick() {
        ConfigurationSection s = config();
        boolean on = s != null && s.getBoolean("enabled", true) && darkforest.textures().enabled();
        for (LivingEntity entity : owners.values()) {
            UUID id = entity.getUniqueId();
            List<Badge> own = of(id);
            if (own.isEmpty() || !entity.isValid() || !on) {
                hide(id);
                if (own.isEmpty() || !entity.isValid()) {
                    badges.remove(id);
                    owners.remove(id);
                }
                continue;
            }
            Scheduler.runOwned(plugin, entity, () -> follow(entity, own.stream().filter(badge -> badge.harmful() || s.getBoolean("buffs", true)).limit(Math.clamp(s.getInt("max", 6), 1, 12)).toList(), s));
        }
    }

    private void follow(LivingEntity entity, List<Badge> own, ConfigurationSection s) {
        if (own.isEmpty() || entity.isInvisible() || entity.hasPotionEffect(PotionEffectType.INVISIBILITY)) { // 숨은 사람의 자리를 알려 주지 않음
            hide(entity.getUniqueId());
            return;
        }
        float size = (float) Math.clamp(s.getDouble("size", 0.4), 0.1, 2);
        Location at = entity.getLocation().add(0, entity.getHeight() + (entity instanceof Player || entity.isCustomNameVisible() ? 0.75 : 0.4), 0);
        at.setYaw(0);
        at.setPitch(0);
        StringBuilder key = new StringBuilder();
        for (Badge badge : own) key.append(badge.id()).append(badge.count()).append(' ');
        Overhead over = overheads.computeIfAbsent(entity.getUniqueId(), ignored -> new Overhead());
        if (!over.shown.contentEquals(key) || over.parts.stream().anyMatch(part -> !part.isValid() || part.getWorld() != at.getWorld())) {
            drop(over);
            over.shown = key.toString();
            over.age = 0;
            for (int i = 0; i < own.size(); i++) {
                float x = (i - (own.size() - 1) / 2f) * size * 1.05f;
                over.parts.add(icon("status_" + own.get(i).id(), at, x, 0, 0, size));
                String count = own.get(i).count() > 0 ? String.valueOf(Math.min(99, own.get(i).count())) : "";
                for (int digit = 0; digit < count.length(); digit++) over.parts.add(icon("status_num_" + count.charAt(digit), at, x + size * (0.3f - 0.22f * (count.length() - 1 - digit)), -size * 0.24f, 0.02f, size * 0.62f));
            }
        } else for (ItemDisplay part : over.parts) Scheduler.runOwned(plugin, part, () -> {
            if (part.isValid()) Scheduler.teleport(plugin, part, at);
        });
        if (over.age++ % 10 == 0) for (Entity near : at.getWorld().getNearbyEntities(at, range(s), range(s), range(s), other -> other instanceof Player viewer && viewer != entity && darkforest.textures().visibleTo(viewer))) {
            List<ItemDisplay> parts = List.copyOf(over.parts);
            Scheduler.runOwned(plugin, near, () -> parts.forEach(part -> { if (part.isValid()) ((Player) near).showEntity(plugin, part); }));
        }
    }

    private static double range(ConfigurationSection s) { return Math.clamp(s.getDouble("distance", 24), 1, 64); }

    private ItemDisplay icon(String name, Location at, float x, float y, float z, float size) {
        ItemStack item = icons.computeIfAbsent(name, key -> SnowItem.of(Material.PAPER).texture(ItemTexture.fromId("darkforest:item/" + key)).build());
        return at.getWorld().spawn(at, ItemDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setVisibleByDefault(false);
            spawned.setBillboard(Display.Billboard.CENTER);
            spawned.setBrightness(new Display.Brightness(15, 15));
            spawned.setTeleportDuration(3);
            spawned.setTransformation(new Transformation(new Vector3f(x, y, z), new Quaternionf(), new Vector3f(size, size, 0.01f), new Quaternionf()));
            spawned.setItemStack(item);
        });
    }

    private void hide(UUID id) {
        Overhead over = overheads.remove(id);
        if (over != null) drop(over);
    }

    private void drop(Overhead over) {
        for (ItemDisplay part : over.parts) Scheduler.runOwned(plugin, part, part::remove);
        over.parts.clear();
    }

    void shutdown() {
        for (Overhead over : overheads.values()) for (ItemDisplay part : over.parts) try { part.remove(); } catch (RuntimeException ignored) { } // Folia에서는 서버가 지움
        overheads.clear();
    }
}
