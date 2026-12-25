package io.github.lumpq.darkforest.core.game;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.util.GameRules;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.LinkedHashMap;
import java.util.Map;

/** world.yml 의 게임룰 적용·동기화와 탭 목록 핑 표시 */
public final class GameRuleModule implements Listener {
    private record Managed(GameRule<Boolean> rule, boolean defaultValue) {}

    private final JavaPlugin plugin;
    private final Map<String, Managed> rules = new LinkedHashMap<>();
    private final GameRule<Integer> sleeping = GameRules.find(Integer.class, "PLAYERS_SLEEPING_PERCENTAGE");
    private SnowTask pingTask;

    public GameRuleModule(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
        addRule("keep-inventory", "keep_inventory", "KEEP_INVENTORY", "KEEP_INVENTORY", false);
        addRule("spawn-phantoms", "spawn_phantoms", "SPAWN_PHANTOMS", "DO_INSOMNIA", false);
        addRule("show-advancement-messages", "show_advancement_messages", "SHOW_ADVANCEMENT_MESSAGES", "ANNOUNCE_ADVANCEMENTS", false);
        addRule("show-death-messages", "show_death_messages", "SHOW_DEATH_MESSAGES", "SHOW_DEATH_MESSAGES", false);
        addRule("locator-bar", "locator_bar", "LOCATOR_BAR", "LOCATOR_BAR", false);
        addRule("immediate-respawn", "immediate_respawn", "IMMEDIATE_RESPAWN", "DO_IMMEDIATE_RESPAWN", true);
        addRule("reduced-debug-info", "reduced_debug_info", "REDUCED_DEBUG_INFO", "REDUCED_DEBUG_INFO", true);
    }

    private void addRule(String configKey, String registryKey, String modernField, String legacyField,
                         boolean defaultValue) {
        GameRule<Boolean> rule = GameRules.find(modernField, legacyField);
        if (rule == null) {
            plugin.getLogger().warning("게임룰을 찾을 수 없습니다: " + registryKey);
            return;
        }
        rules.put(configKey, new Managed(rule, defaultValue));
    }

    public void start() {
        applyAll();
        startPing();
    }

    public void reload() {
        Scheduler.runGlobal(plugin, () -> {
            stop();
            start();
        });
    }

    public void stop() {
        if (pingTask == null) return;
        pingTask.cancel();
        pingTask = null;
        for (Player player : Bukkit.getOnlinePlayers()) DarkforestImpl.get().platform().listFooter(player, "");
    }

    private boolean disabled() {
        return !plugin.getConfig().getBoolean("gamerules.enabled", true);
    }

    /** Folia는 전역 region에서만 게임룰을 바꿀 수 있음 */
    private void applyAll() {
        Scheduler.runGlobal(plugin, () -> Bukkit.getWorlds().forEach(this::apply));
    }

    private void apply(World world) {
        if (disabled()) return;
        rules.forEach((key, managed) -> {
            boolean value = plugin.getConfig().getBoolean("gamerules.rules." + key, managed.defaultValue());
            if (!Boolean.valueOf(value).equals(world.getGameRuleValue(managed.rule()))) {
                world.setGameRule(managed.rule(), value);
            }
        });
        int percentage = Math.clamp(plugin.getConfig().getInt("gamerules.rules.players-sleeping-percentage", 0), 0, 101);
        if (sleeping != null && !Integer.valueOf(percentage).equals(world.getGameRuleValue(sleeping))) world.setGameRule(sleeping, percentage);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        Scheduler.runGlobal(plugin, () -> apply(event.getWorld()));
    }

    private void startPing() {
        if (!plugin.getConfig().getBoolean("gamerules.ping-display.enabled", true)) return;
        String format = plugin.getConfig().getString("gamerules.ping-display.format", "<gray>핑: <green>{ping}ms</green></gray>");
        pingTask = Scheduler.runGlobalTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                Scheduler.runEntity(plugin, player, () -> DarkforestImpl.get().platform().listFooter(player, Mini.mm(format.replace("{ping}", String.valueOf(player.getPing())))));
            }
        }, 20L, 40L);
    }
}
