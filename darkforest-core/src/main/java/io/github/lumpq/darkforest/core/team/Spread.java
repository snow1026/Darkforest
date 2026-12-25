package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** 가문들을 맵 전체에 서로 멀리 떨어뜨릴 위치를 찾습니다. */
public final class Spread {
    private final DarkforestImpl darkforest;
    private final Random random = new Random();

    Spread(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private ConfigurationSection config() {
        return darkforest.plugin().getConfig().getConfigurationSection("game.spread");
    }

    /** @return 설정한 월드. 비어 있으면 기본 월드, 없는 이름이면 null */
    World world() {
        String name = config().getString("world", "");
        return name.isBlank() ? Bukkit.getWorlds().getFirst() : Bukkit.getWorld(name);
    }

    /**
     * count개의 안전한 위치를 차례로 찾음. 모두 찾지 못하면 예외로 완료.
     *
     * @param taken 이미 사용 중인 위치
     */
    CompletableFuture<List<Location>> find(World world, int count, List<Location> taken) {
        ConfigurationSection c = config();
        double half = c.getDouble("radius", 0);
        double margin = Math.max(0, c.getDouble("border-margin", 200));
        Location center = world.getWorldBorder().getCenter();
        double border = Math.max(16, world.getWorldBorder().getSize() / 2 - margin);
        half = half <= 0 ? border : Math.min(half, border);
        List<double[]> used = new ArrayList<>();
        for (Location location : taken) if (world.equals(location.getWorld())) used.add(new double[]{location.getX(), location.getZ()});
        return next(world, center.getX(), center.getZ(), half, count, used, new ArrayList<>(), 0);
    }

    private CompletableFuture<List<Location>> next(World world, double cx, double cz, double half, int count,
                                                   List<double[]> used, List<Location> found, int attempt) {
        if (found.size() >= count) return CompletableFuture.completedFuture(found);
        if (attempt >= Math.max(1, config().getInt("max-attempts", 40))) {
            return CompletableFuture.failedFuture(new IllegalStateException("안전한 위치를 찾지 못했습니다. team.yml 의 spread 를 확인하세요."));
        }
        double[] point = farthest(used, cx, cz, half, random);
        return surface(world, point[0], point[1]).thenCompose(location -> {
            if (location == null) return next(world, cx, cz, half, count, used, found, attempt + 1);
            used.add(point);
            found.add(location);
            return next(world, cx, cz, half, count, used, found, 0);
        });
    }

    /** 무작위 후보 중 이미 정한 위치들과 가장 먼 곳 */
    static double[] farthest(List<double[]> used, double cx, double cz, double half, Random random) {
        double[] best = null;
        double bestDistance = -1;
        int candidates = used.isEmpty() ? 1 : 24 * used.size();
        for (int i = 0; i < candidates; i++) {
            double[] point = {cx + (random.nextDouble() * 2 - 1) * half, cz + (random.nextDouble() * 2 - 1) * half};
            double nearest = Double.MAX_VALUE;
            for (double[] other : used) nearest = Math.min(nearest, Math.hypot(point[0] - other[0], point[1] - other[1]));
            if (nearest > bestDistance) {
                bestDistance = nearest;
                best = point;
            }
        }
        return best;
    }

    /** 그 자리를 소유한 스레드에서 호출 */
    private Location ground(World world, int x, int z) {
        Block ground = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        // 파일런 위의 배리어 기둥은 최대 높이까지 이어지므로 그 위로 보내지 않음
        boolean safe = ground.getType().isSolid() && ground.getType() != Material.BARRIER && !avoided().contains(ground.getType()) && !Tag.LOGS.isTagged(ground.getType())
                && ground.getRelative(0, 1, 0).isPassable() && ground.getRelative(0, 2, 0).isPassable()
                && !ground.getRelative(0, 1, 0).isLiquid();
        return safe ? ground.getLocation().add(0.5, 1, 0.5) : null;
    }

    /** 중심에서 가까운 순서의 칸. 중심 칸은 빠짐 */
    static List<int[]> ring(int radius) {
        List<int[]> out = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) if ((x != 0 || z != 0) && x * x + z * z <= radius * radius) out.add(new int[]{x, z});
        out.sort(java.util.Comparator.comparingInt(at -> at[0] * at[0] + at[1] * at[1]));
        return out;
    }

    /** 중심에서 가장 가까운 지상. 그 자리를 소유한 스레드에서 호출. 설 곳이 없으면 null */
    Location near(Location center, int radius) {
        World world = center.getWorld();
        if (world == null || world.hasCeiling()) return null; // 천장이 있는 월드는 천장 위가 가장 높음
        for (int[] at : ring(radius)) {
            Location found = ground(world, center.getBlockX() + at[0], center.getBlockZ() + at[1]);
            if (found != null) return found;
        }
        return null;
    }

    /** {@link #near}를 어느 스레드에서든 호출 */
    CompletableFuture<Location> nearLater(Location center, int radius) {
        World world = center.getWorld();
        if (world == null) return CompletableFuture.completedFuture(null);
        List<CompletableFuture<?>> chunks = new ArrayList<>();
        for (int x = center.getBlockX() - radius >> 4; x <= center.getBlockX() + radius >> 4; x++) {
            for (int z = center.getBlockZ() - radius >> 4; z <= center.getBlockZ() + radius >> 4; z++) chunks.add(darkforest.platform().loadChunk(world, x, z));
        }
        CompletableFuture<Location> result = new CompletableFuture<>();
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> {
            if (error != null) result.completeExceptionally(error);
            else Scheduler.runAt(darkforest.plugin(), center, () -> {
                try {
                    result.complete(near(center, radius));
                } catch (RuntimeException e) {
                    result.completeExceptionally(e);
                }
            });
        });
        return result;
    }

    /** 그 자리의 땅 위. 물, 용암, 피해야 할 블록이거나 설 자리가 없으면 null */
    CompletableFuture<Location> surface(World world, double x, double z) {
        CompletableFuture<Location> result = new CompletableFuture<>();
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        darkforest.platform().loadChunk(world, bx >> 4, bz >> 4).whenComplete((ignored, error) -> {
            if (error != null) {
                result.completeExceptionally(error);
                return;
            }
            Scheduler.runAt(darkforest.plugin(), new Location(world, bx, 64, bz), () -> {
                try {
                    result.complete(ground(world, bx, bz));
                } catch (RuntimeException e) {
                    result.completeExceptionally(e);
                }
            });
        });
        return result;
    }

    private Set<Material> avoided() {
        return config().getStringList("avoid-blocks").stream().map(name -> Material.matchMaterial(name.toUpperCase(Locale.ROOT)))
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
    }
}
