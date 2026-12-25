package io.github.lumpq.darkforest.core.game.world;

import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.configuration.file.FileConfiguration;

public record WorldSettings(
        boolean borderEnabled,
        double borderSize,
        double borderCenterX,
        double borderCenterZ,
        boolean compassEnabled,
        double compassTargetX,
        double compassTargetY,
        double compassTargetZ
) {
    private static final double MAX_BORDER_SIZE = 59_999_968.0;

    public static WorldSettings from(FileConfiguration config) {
        double borderSize = finite(config.getDouble("world.border.size", 40_000), 40_000);
        if (borderSize < 1) borderSize = 40_000;
        borderSize = Math.min(borderSize, MAX_BORDER_SIZE);
        return new WorldSettings(
                config.getBoolean("world.border.enabled", true),
                borderSize,
                finite(config.getDouble("world.border.center-x", 0), 0),
                finite(config.getDouble("world.border.center-z", 0), 0),
                config.getBoolean("world.compass.enabled", true),
                finite(config.getDouble("world.compass.target-x", 0), 0),
                finite(config.getDouble("world.compass.target-y", 0), 0),
                finite(config.getDouble("world.compass.target-z", 0), 0)
        );
    }

    public void applyBorder(World world) {
        if (!borderEnabled) return;
        WorldBorder border = world.getWorldBorder();
        border.setCenter(borderCenterX, borderCenterZ);
        border.setSize(borderSize);
    }

    private static double finite(double value, double fallback) {
        return Double.isFinite(value) ? value : fallback;
    }
}