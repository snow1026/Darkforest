package io.github.lumpq.darkforest.core.avatar;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Pose;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** players.yml 의 avatar 구역 */
public record AvatarSettings(
        boolean enabled, boolean registeredOnly, Set<String> skipGamemodes,
        Pose pose, boolean immovable, boolean gravity, boolean showName,
        boolean syncEquipment, boolean syncHealth, boolean keepChunkLoaded, boolean teleportToAvatar,
        boolean killable, boolean environmentDamage, boolean despawnUnregistered,
        boolean killOnJoin, boolean dropOnAvatarDeath, boolean noAvatarIfDead, String deathBroadcast,
        boolean gui, boolean editable, double maxDistance, boolean showHead, boolean filler, String fillerMaterial,
        boolean restrictArmorSlot, boolean bindingLock, boolean bindingEverywhere,
        boolean hitbox, boolean slimeHitbox, Set<Pose> hitboxPoses,
        int segments, double length, double width, double height
) {
    private static final Set<Pose> MANNEQUIN_POSES = EnumSet.of(
            Pose.STANDING, Pose.SNEAKING, Pose.SWIMMING, Pose.FALL_FLYING, Pose.SLEEPING);

    public static AvatarSettings load(FileConfiguration c) {
        Set<Pose> hitboxPoses = EnumSet.noneOf(Pose.class);
        List<String> names = c.getStringList("avatar.hitbox.poses");
        for (String name : names) {
            Pose p = pose(name, null);
            if (p != null) hitboxPoses.add(p);
        }
        return new AvatarSettings(
                c.getBoolean("avatar.enabled", true),
                c.getBoolean("avatar.registered-only", true),
                Set.copyOf(c.getStringList("avatar.skip-gamemodes").stream()
                        .map(s -> s.toUpperCase(Locale.ROOT)).toList()),
                pose(c.getString("avatar.pose", "SLEEPING"), Pose.SLEEPING),
                c.getBoolean("avatar.immovable", true),
                c.getBoolean("avatar.gravity", true),
                c.getBoolean("avatar.show-name", true),
                c.getBoolean("avatar.sync-equipment", true),
                c.getBoolean("avatar.sync-health", true),
                c.getBoolean("avatar.keep-chunk-loaded", true),
                c.getBoolean("avatar.teleport-to-avatar", true),
                c.getBoolean("avatar.killable", true),
                c.getBoolean("avatar.environment-damage", true),
                c.getBoolean("avatar.despawn-unregistered", true),
                c.getBoolean("avatar.death.kill-on-join", true),
                !c.getString("avatar.death.drop-mode", "AVATAR").equalsIgnoreCase("REJOIN"),
                c.getBoolean("avatar.death.no-avatar-if-dead", true),
                c.getString("avatar.death.broadcast", "<red>{name} 의 아바타가 죽었습니다.</red>"),
                c.getBoolean("avatar.gui.enabled", true),
                c.getBoolean("avatar.gui.editable", true),
                c.getDouble("avatar.gui.max-distance", 8),
                c.getBoolean("avatar.gui.show-head", true),
                c.getBoolean("avatar.gui.filler", true),
                c.getString("avatar.gui.filler-material", "GRAY_STAINED_GLASS_PANE"),
                c.getBoolean("avatar.gui.restrict-armor-slot", true),
                c.getBoolean("avatar.gui.binding-curse.lock", true),
                c.getString("avatar.gui.binding-curse.scope", "ARMOR").equalsIgnoreCase("ALL"),
                c.getBoolean("avatar.hitbox.enabled", true),
                c.getString("avatar.hitbox.type", "INTERACTION").equalsIgnoreCase("SLIME"),
                names.isEmpty() ? EnumSet.of(Pose.SLEEPING) : hitboxPoses,
                Math.clamp(c.getInt("avatar.hitbox.segments", 3), 1, 8),
                Math.max(0.1, c.getDouble("avatar.hitbox.length", 1.8)),
                Math.max(0.1, c.getDouble("avatar.hitbox.width", 0.7)),
                Math.max(0.1, c.getDouble("avatar.hitbox.height", 0.6)));
    }

    private static Pose pose(String name, Pose fallback) {
        if (name == null) return fallback;
        String n = name.toUpperCase(Locale.ROOT);
        if (n.equals("CROUCHING")) n = "SNEAKING";
        try {
            Pose p = Pose.valueOf(n);
            return MANNEQUIN_POSES.contains(p) ? p : fallback;
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
