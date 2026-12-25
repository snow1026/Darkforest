package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.game.world.WorldSettings;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

/** 가문마다 다른 네더 월드로 보냅니다. */
public final class FamilyNetherListener implements Listener {
    private static final String WORLD_PREFIX = "darkforest_family_nether_";
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;

    public FamilyNetherListener(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        FamilyService families = darkforest.familyService();
        if (families == null || !families.separateNetherEnabled()) return;
        Location destination = event.getTo();
        if (destination == null || destination.getWorld() == null
                || destination.getWorld().getEnvironment() != World.Environment.NETHER) return;

        FamilyData family = family(event.getPlayer());
        if (family == null) {
            deny(event.getPlayer());
            event.setCancelled(true);
            return;
        }
        try {
            World world = familyNether(family);
            event.setTo(new Location(world, destination.getX(), destination.getY(), destination.getZ(),
                    destination.getYaw(), destination.getPitch()));
        } catch (RuntimeException error) {
            plugin.getLogger().warning("가문 네더 월드를 준비하지 못했습니다 (" + family.familyName() + "): " + error.getMessage());
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event instanceof PlayerPortalEvent) return;
        FamilyService families = darkforest.familyService();
        Location destination = event.getTo();
        if (families == null || !families.separateNetherEnabled() || destination == null
                || destination.getWorld() == null || destination.getWorld().getEnvironment() != World.Environment.NETHER) return;

        FamilyData family = family(event.getPlayer());
        if (family == null || !destination.getWorld().getName().equals(worldName(family.familyName()))) {
            deny(event.getPlayer());
            event.setCancelled(true);
        }
    }

    private FamilyData family(Player player) {
        if (darkforest.auth() == null) return null;
        AuthUser user = darkforest.auth().store().byUuid(player.getUniqueId());
        return user == null || darkforest.familyService() == null ? null : darkforest.familyService().store().containing(user.userName());
    }

    private World familyNether(FamilyData family) {
        String worldName = worldName(family.familyName());
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            long seed = UUID.nameUUIDFromBytes(family.familyName().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))
                    .getMostSignificantBits();
            world = Bukkit.createWorld(new WorldCreator(worldName).environment(World.Environment.NETHER).seed(seed));
        }
        if (world == null) throw new IllegalStateException("월드 생성에 실패했습니다: " + worldName);
        WorldSettings.from(plugin.getConfig()).applyBorder(world);
        return world;
    }

    private static String worldName(String familyName) {
        String id = UUID.nameUUIDFromBytes(familyName.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "");
        return WORLD_PREFIX + id;
    }

    private static void deny(Player player) {
        TextUtil.send(player, Mini.red("가문에 속한 사용자만 네더에 들어갈 수 있습니다."));
    }
}