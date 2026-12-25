package io.github.lumpq.darkforest.core.pylon;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.UUID;

/** 설치된 파일런 하나 */
public final class PylonData {
    String id = UUID.randomUUID().toString();
    volatile String family = "";
    String world = "";
    int x, y, z;
    volatile boolean active;
    String placedBy = "";
    String placedAt = "";

    public String id() { return id; }
    public String family() { return family; }
    public boolean active() { return active; }

    /** @return 월드가 없으면 null */
    public Location location() {
        World loaded = Bukkit.getWorld(world);
        return loaded == null ? null : new Location(loaded, x, y, z);
    }

    boolean at(Block block) {
        return block.getX() == x && block.getY() == y && block.getZ() == z && block.getWorld().getName().equals(world);
    }

    /** 파일런 바로 위 기둥에 있는 블록인지 */
    boolean above(Block block) {
        return block.getX() == x && block.getZ() == z && block.getY() > y && block.getWorld().getName().equals(world);
    }

    /** 보호 구역은 높이 제한이 없음. half는 한 변의 절반 */
    boolean covers(Location location, double half) {
        return location.getWorld() != null && location.getWorld().getName().equals(world)
                && Math.abs(location.getX() - (x + 0.5)) <= half && Math.abs(location.getZ() - (z + 0.5)) <= half;
    }

    String coordinates() { return x + ", " + y + ", " + z; }
}
