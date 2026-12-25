package io.github.lumpq.darkforest.core.game.nether;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.time.Duration;
import java.util.Locale;
import java.util.Random;

/** 네더 화염 규칙 + 워든 화염저항 포션 드롭 */
public final class NetherListener implements Listener {

    private final JavaPlugin plugin;
    private final Random rnd = new Random();

    public NetherListener(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
    }

    /** nether-fire.check-interval-ticks 마다 호출 */
    public void tick() {
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("nether-fire.enabled", true)) return;
        int ticks = cfg.getInt("nether-fire.ignite-ticks", 100);
        boolean skipWater = cfg.getBoolean("nether-fire.skip-in-water", true);

        for (Player player : Bukkit.getOnlinePlayers()) {
            Scheduler.runEntity(plugin, player, () -> {
                if (player.getWorld().getEnvironment() != World.Environment.NETHER) return;
                if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return;
                if (player.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) {
                    if (player.getFireTicks() > 0) player.setFireTicks(0);
                    return;
                }
                if (skipWater && player.isInWater()) return;
                if (player.getFireTicks() < ticks) player.setFireTicks(ticks);
            });
        }
    }

    /** 화염저항 효과가 있으면 네더에서 화염 계열 피해 완전 무효 */
    @EventHandler(ignoreCancelled = true)
    public void onFireDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (p.getWorld().getEnvironment() != World.Environment.NETHER) return;
        switch (e.getCause()) {
            case FIRE, FIRE_TICK, LAVA -> {
                if (p.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) {
                    e.setCancelled(true);
                    p.setFireTicks(0);
                }
            }
            default -> { }
        }
    }

    @EventHandler
    public void onWardenDeath(EntityDeathEvent e) {
        if (e.getEntityType() != EntityType.WARDEN) return;
        var s = plugin.getConfig().getConfigurationSection("warden-drop");
        if (s == null || !s.getBoolean("enabled", true)) return;
        if (rnd.nextDouble() > s.getDouble("chance", 1.0)) return;

        Material mat = Material.matchMaterial(s.getString("potion-type", "POTION").toUpperCase(Locale.ROOT));
        if (mat != Material.POTION && mat != Material.SPLASH_POTION && mat != Material.LINGERING_POTION) {
            mat = Material.POTION;
        }
        Duration dur = Durations.parse(s.getString("duration", "3h"), Duration.ofHours(3));
        int ticks = (int) Math.min(Integer.MAX_VALUE, dur.toSeconds() * 20L);

        var item = new ItemStack(mat, Math.max(1, s.getInt("amount", 1)));
        ItemUtil.editMeta(item, PotionMeta.class, meta -> {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, ticks, 0), true);
            meta.setColor(Color.ORANGE);
            TextUtil.displayName(meta, MiniMessage.miniMessage().deserialize(
                    s.getString("name", "<!i><gold>워든의 화염 저항 포션")));
        });
        e.getDrops().add(item);
    }
}
