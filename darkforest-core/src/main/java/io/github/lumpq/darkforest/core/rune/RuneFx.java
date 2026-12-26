package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBook.Rune;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.snowlib.item.SnowItem;
import io.github.lumpq.snowlib.pack.ItemTexture;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * 룬 기술의 그림, 파티클, 소리입니다.
 * 바닐라에는 새 파티클 종류를 더할 수 없으므로, SnowLib 팩에 넣은 그림 6장을 화면에 띄운 아이템으로 빠르게 넘겨 보여 줍니다.
 */
final class RuneFx {
    static final int FRAMES = 6;

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final RuneService runes;
    private final Map<String, ItemStack> frames = new ConcurrentHashMap<>();

    RuneFx(DarkforestImpl darkforest, RuneService runes) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.runes = runes;
    }

    private ItemStack frame(String name, int at) {
        return frames.computeIfAbsent(name + "_" + at, key -> SnowItem.of(Material.PAPER).texture(ItemTexture.fromId("darkforest:item/fx_" + key)).build());
    }

    private boolean enabled() { return runes.config().getBoolean("combat.effects.enabled", true); }

    // ------------------------------------------------------------ 그림
    /** 보는 사람 쪽을 향하는 그림 */
    void burst(String name, Location at, float scale) { play(name, at, new Vector3f(scale), new Quaternionf(), Display.Billboard.CENTER, 1); }

    /** 땅에서 솟아 옆으로만 도는 그림 */
    void rise(String name, Location ground, float width, float height) { play(name, ground.clone().add(0, height / 2, 0), new Vector3f(width, height, width), new Quaternionf(), Display.Billboard.VERTICAL, 1); }

    /** 바라보는 방향과 마주 선 벽. 파도처럼 앞으로 나아가는 것에 씀 */
    void wall(String name, Location ground, float width, float height) {
        Location at = ground.clone().add(0, height / 2, 0);
        at.setPitch(0);
        play(name, at, new Vector3f(width, height, 1), new Quaternionf(), Display.Billboard.FIXED, 1);
    }

    /** 땅에 깔린 그림 */
    void ground(String name, Location ground, float size) {
        Location at = ground.clone().add(0, 0.06, 0);
        at.setPitch(0);
        play(name, at, new Vector3f(size), new Quaternionf().rotateX((float) Math.toRadians(90)), Display.Billboard.FIXED, 2);
    }

    /**
     * 앞으로 휘두르는 검기
     *
     * @param at 보는 방향까지 담은 위치
     * @param roll 앞을 보는 축으로 돌린 각도. 0이면 왼쪽에서 오른쪽
     */
    void slash(String name, Location at, float scale, double roll) {
        // 그림의 위쪽이 앞을 향하도록 눕힌 뒤 기울임. 완전히 눕히면 눈높이에서 보이지 않음
        play(name, at, new Vector3f(scale), new Quaternionf().rotateZ((float) Math.toRadians(roll)).rotateX((float) Math.toRadians(62)), Display.Billboard.FIXED, 1);
    }

    private void play(String name, Location at, Vector3f scale, Quaternionf rotation, Display.Billboard billboard, int slow) {
        ItemDisplay display = sprite(name, at, scale, rotation, billboard);
        if (display != null) next(display, name, 1, interval() * slow);
    }

    private int interval() { return Math.clamp(runes.config().getInt("combat.effects.frame-ticks", 1), 1, 10); }

    private void next(ItemDisplay display, String name, int at, int interval) {
        Scheduler.runEntityLater(plugin, display, () -> {
            if (at >= FRAMES) {
                display.remove();
                return;
            }
            display.setItemStack(frame(name, at));
            next(display, name, at + 1, interval);
        }, interval);
    }

    private List<Player> viewers(Location at) {
        if (at.getWorld() == null || !enabled() || !darkforest.textures().enabled()) return List.of();
        double range = Math.clamp(runes.config().getDouble("combat.effects.view-distance", 40), 1, 128);
        return at.getWorld().getNearbyEntities(at, range, range, range, entity -> entity instanceof Player player && darkforest.textures().visibleTo(player)).stream().map(Player.class::cast).toList();
    }

    /** 첫 장면만 띄움. 지우는 것은 부른 쪽의 몫이며, 볼 사람이 없으면 null */
    ItemDisplay sprite(String name, Location at, Vector3f scale, Quaternionf rotation, Display.Billboard billboard) {
        List<Player> viewers = viewers(at);
        if (viewers.isEmpty()) return null;
        World world = at.getWorld();
        ItemDisplay display = world.spawn(at, ItemDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setVisibleByDefault(false); // 팩을 적용하지 않은 사람에게는 종이로 보이므로
            spawned.setBillboard(billboard);
            spawned.setBrightness(new Display.Brightness(15, 15));
            spawned.setTransformation(new Transformation(new Vector3f(), rotation, scale, new Quaternionf()));
            spawned.setItemStack(frame(name, 0));
        });
        for (Player viewer : viewers) Scheduler.runOwned(plugin, viewer, () -> { if (display.isValid()) viewer.showEntity(plugin, display); });
        return display;
    }

    /** alive 인 동안 그림을 되풀이하고, 끝나면 지움 */
    void loop(ItemDisplay display, String name, int interval, BooleanSupplier alive) { if (display != null) loop(display, name, 1, interval, alive); }

    private void loop(ItemDisplay display, String name, int at, int interval, BooleanSupplier alive) {
        Scheduler.runEntityLater(plugin, display, () -> {
            if (!alive.getAsBoolean()) {
                display.remove();
                return;
            }
            display.setItemStack(frame(name, at % FRAMES));
            loop(display, name, at + 1, interval, alive);
        }, interval);
    }

    /** 띄운 그림을 다음 위치로 부드럽게 옮김 */
    void move(ItemDisplay display, Location to) {
        if (display == null) return;
        Scheduler.runOwned(plugin, display, () -> {
            if (!display.isValid()) return;
            display.setTeleportDuration(2);
            Scheduler.teleport(plugin, display, to);
        });
    }

    /** 두 곳을 잇도록 그림을 늘임. 그림의 오른쪽 끝이 from */
    void stretch(ItemDisplay display, Location from, Location to, float width, double turn) {
        if (display == null) return;
        Vector way = to.toVector().subtract(from.toVector());
        Location middle = from.clone().add(way.clone().multiply(0.5));
        middle.setYaw(0);
        middle.setPitch(0);
        Transformation shape = tie(way, width, turn);
        Scheduler.runOwned(plugin, display, () -> {
            if (!display.isValid()) return;
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(2);
            display.setTransformation(shape);
            display.setTeleportDuration(2);
            Scheduler.teleport(plugin, display, middle);
        });
    }

    private static Transformation tie(Vector way, float width, double turn) {
        Quaternionf rotation = way.lengthSquared() < 1e-6 ? new Quaternionf() : new Quaternionf().rotationTo(new Vector3f(1, 0, 0), way.toVector3f().normalize());
        return new Transformation(new Vector3f(), rotation.rotateX((float) turn), new Vector3f((float) Math.max(0.1, way.length()), width, 1), new Quaternionf());
    }

    /** 대상을 얼음 속에 가둔 모습. 리소스팩을 적용하지 않은 사람에게는 얼음 블록 */
    void ice(LivingEntity target, int ticks) {
        if (!enabled()) return;
        float width = (float) target.getWidth() * 1.35f, height = (float) target.getHeight() * 1.12f;
        Location at = target.getLocation();
        at.setYaw(0);
        at.setPitch(0);
        BlockDisplay ice = target.getWorld().spawn(at, BlockDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setBlock(Material.ICE.createBlockData());
            spawned.setTransformation(new Transformation(new Vector3f(-width / 2, 0, -width / 2), new Quaternionf(), new Vector3f(width, height, width), new Quaternionf()));
        });
        Scheduler.runEntityLater(plugin, ice, ice::remove, Math.max(1, ticks));
        for (Player viewer : viewers(at)) Scheduler.runOwned(plugin, viewer, () -> viewer.hideEntity(plugin, ice));
        float size = height * 1.45f;
        ItemDisplay crystal = sprite("freeze", at.clone().add(0, size * 0.47, 0), new Vector3f(size), new Quaternionf(), Display.Billboard.VERTICAL);
        if (crystal == null) return;
        for (int frame = 1; frame < FRAMES; frame++) { // 앞의 4장은 얼어붙는 모습, 뒤의 2장은 깨지는 모습
            int shown = frame;
            Scheduler.runEntityLater(plugin, crystal, () -> crystal.setItemStack(frame("freeze", shown)), frame < 4 ? frame * 2L : Math.max(8, ticks) + (frame - 4) * 2L);
        }
        Scheduler.runEntityLater(plugin, crystal, crystal::remove, Math.max(8, ticks) + 4L);
    }

    // ------------------------------------------------------------ 바닐라 파티클
    void particles(Location at, String name, int count, double spread) {
        if (at.getWorld() == null || !name.matches("[a-z_]+")) return;
        Particle particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(name));
        if (particle != null && particle.getDataType() == Void.class) at.getWorld().spawnParticle(particle, at, count, spread, spread, spread, 0.03);
    }

    /** 색이 있는 가루 */
    void dust(Location at, int rgb, float size, int count, double spread) {
        if (at.getWorld() != null) at.getWorld().spawnParticle(Particle.DUST, at, count, spread, spread, spread, 0, new Particle.DustOptions(Color.fromRGB(rgb), size));
    }

    /** 블록이 부서지는 조각 */
    void debris(Location at, Material material, int count, double spread) {
        if (at.getWorld() != null) at.getWorld().spawnParticle(Particle.BLOCK, at, count, spread, 0.1, spread, 0.1, material.createBlockData());
    }

    void ring(Location center, double radius, String particle) {
        int points = (int) Math.clamp(radius * 8, 12, 48);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            particles(center.clone().add(Math.cos(angle) * radius, 0.3, Math.sin(angle) * radius), particle, 1, 0.05);
        }
    }

    // ------------------------------------------------------------ 소리
    /** runes.yml 의 elements.속성.sounds.이름 에 적힌 소리를 모두 냄 */
    void sound(Location at, Rune rune, String name) { sound(at, rune, name, 0); }

    /** @param raise 음 높이에 더할 값 */
    void sound(Location at, Rune rune, String name, float raise) {
        if (at.getWorld() == null) return;
        for (Map<?, ?> sound : runes.config().getMapList("elements." + rune.element().id() + ".sounds." + name)) {
            String key = String.valueOf(sound.get("sound")).trim().toLowerCase(Locale.ROOT);
            if (key.isEmpty() || key.equals("none") || key.equals("null")) continue;
            at.getWorld().playSound(at, key, SoundCategory.PLAYERS, number(sound.get("volume")), Math.clamp(number(sound.get("pitch")) + raise, 0.5f, 2f));
        }
    }

    private static float number(Object value) { return value instanceof Number number ? number.floatValue() : 1f; }

    /** 대상의 가운데 */
    static Location middle(LivingEntity target) { return target.getLocation().add(0, target.getHeight() / 2, 0); }
}
