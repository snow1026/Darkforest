package io.github.lumpq.darkforest.core.family;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.Objects;

/** 팀 게임을 시작할 때 정해지는 가문의 시작 위치 */
public record FamilySpawn(String world, double x, double y, double z, float yaw) {
    public static FamilySpawn of(Location location) {
        return new FamilySpawn(Objects.requireNonNull(location.getWorld()).getName(), location.getX(), location.getY(), location.getZ(), location.getYaw());
    }

    /** @return 월드가 없으면 null */
    public Location location() {
        World loaded = world == null ? null : Bukkit.getWorld(world);
        return loaded == null ? null : new Location(loaded, x, y, z, yaw, 0);
    }
}
