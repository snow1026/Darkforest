package io.github.lumpq.darkforest.game;

import io.github.lumpq.darkforest.Darkforest;
import io.papermc.paper.event.world.WorldGameRuleChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** config.yml 의 gamerules 적용·동기화와 탭 목록 핑 표시 */
public final class GameRuleModule implements Listener {
    private record Managed(GameRule<Boolean> rule, boolean defaultValue) {}

    private final Darkforest plugin;
    private final Map<String, Managed> rules = new LinkedHashMap<>();
    /** 플러그인이 직접 바꾸는 중에는 config 동기화를 하지 않음 */
    private boolean applying;
    private BukkitTask pingTask;

    public GameRuleModule(Darkforest plugin) {
        this.plugin = plugin;
        rules.put("keep-inventory", new Managed(GameRules.KEEP_INVENTORY, false));
        rules.put("spawn-phantoms", new Managed(GameRules.SPAWN_PHANTOMS, false));
        rules.put("show-advancement-messages", new Managed(GameRules.SHOW_ADVANCEMENT_MESSAGES, false));
        rules.put("show-death-messages", new Managed(GameRules.SHOW_DEATH_MESSAGES, false));
        rules.put("locator-bar", new Managed(GameRules.LOCATOR_BAR, false));
        rules.put("reduced-debug-info", new Managed(GameRules.REDUCED_DEBUG_INFO, true));
    }

    public void start() {
        Bukkit.getWorlds().forEach(this::apply);
        startPing();
    }

    public void reload() {
        stop();
        start();
    }

    public void stop() {
        if (pingTask == null) return;
        pingTask.cancel();
        pingTask = null;
        for (Player player : Bukkit.getOnlinePlayers()) player.sendPlayerListFooter(Component.empty());
    }

    private boolean disabled() {
        return !plugin.getConfig().getBoolean("gamerules.enabled", true);
    }

    private void apply(World world) {
        if (disabled()) return;
        applying = true;
        try {
            rules.forEach((key, managed) -> {
                boolean value = plugin.getConfig()
                        .getBoolean("gamerules.rules." + key, managed.defaultValue());
                if (!Boolean.valueOf(value).equals(world.getGameRuleValue(managed.rule()))) {
                    world.setGameRule(managed.rule(), value);
                }
            });
        } finally {
            applying = false;
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        apply(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameRuleChange(WorldGameRuleChangeEvent event) {
        if (applying || disabled() || !plugin.getConfig().getBoolean("gamerules.sync-config", true)) return;
        for (var entry : rules.entrySet()) {
            if (!entry.getValue().rule().equals(event.getGameRule())) continue;
            World world = event.getWorld();
            GameRule<Boolean> rule = entry.getValue().rule();
            String path = "gamerules.rules." + entry.getKey();
            // 이벤트 시점에는 아직 반영 전이므로 다음 틱에 실제 값을 읽음
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                Boolean value = world.getGameRuleValue(rule);
                if (!save(path, value)) return;
                Bukkit.getWorlds().forEach(this::apply);
            });
            return;
        }
    }

    /** 직접 수정한 다른 설정을 덮어쓰지 않도록 파일을 새로 읽어 한 값만 저장 */
    private boolean save(String path, boolean value) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file);   // 문법 오류가 있으면 저장하지 않음
            yaml.set(path, value);
            yaml.save(file);
            plugin.getConfig().set(path, value);
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("게임룰을 config.yml 에 저장하지 못했습니다: " + e.getMessage());
            return false;
        }
    }

    private void startPing() {
        if (!plugin.getConfig().getBoolean("gamerules.ping-display.enabled", true)) return;
        String format = plugin.getConfig()
                .getString("gamerules.ping-display.format", "<gray>핑: <green>{ping}ms</green></gray>");
        pingTask = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.sendPlayerListFooter(MiniMessage.miniMessage().deserialize(format.replace("{ping}", String.valueOf(player.getPing()))));
            }
        }, 20L, 40L);
    }
}
