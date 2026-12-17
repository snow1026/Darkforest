package io.github.lumpq.darkforest.game;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.platform.PlatformAdapters;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import io.github.lumpq.darkforest.platform.PlatformText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** config.yml 의 gamerules 적용·동기화와 탭 목록 핑 표시 */
public final class GameRuleModule implements Listener {
    private record Managed(GameRule<Boolean> rule, boolean defaultValue) {}

    private final Darkforest plugin;
    private final Map<String, Managed> rules = new LinkedHashMap<>();
    private PlatformScheduler.TaskHandle pingTask;

    public GameRuleModule(Darkforest plugin) {
        this.plugin = plugin;
        addRule("keep-inventory", "keep_inventory", "KEEP_INVENTORY", "KEEP_INVENTORY", false);
        addRule("spawn-phantoms", "spawn_phantoms", "SPAWN_PHANTOMS", "DO_INSOMNIA", false);
        addRule("show-advancement-messages", "show_advancement_messages",
                "SHOW_ADVANCEMENT_MESSAGES", "ANNOUNCE_ADVANCEMENTS", false);
        addRule("show-death-messages", "show_death_messages", "SHOW_DEATH_MESSAGES", "SHOW_DEATH_MESSAGES", false);
        addRule("locator-bar", "locator_bar", "LOCATOR_BAR", "LOCATOR_BAR", false);
        addRule("reduced-debug-info", "reduced_debug_info", "REDUCED_DEBUG_INFO", "REDUCED_DEBUG_INFO", true);
    }

    private void addRule(String configKey, String registryKey, String modernField, String legacyField,
                         boolean defaultValue) {
        GameRule<Boolean> rule = PlatformAdapters.current().gameRule(
                "minecraft:" + registryKey, modernField, legacyField, Boolean.class);
        if (rule == null) {
            plugin.getLogger().warning("게임룰을 찾을 수 없습니다: " + registryKey);
            return;
        }
        rules.put(configKey, new Managed(rule, defaultValue));
    }

    public void start() {
        Bukkit.getWorlds().forEach(this::apply);
        startPing();
    }

    public void reload() {
        PlatformScheduler.runGlobal(plugin, () -> {
            stop();
            start();
        });
    }

    public void stop() {
        if (pingTask == null) return;
        pingTask.cancel();
        pingTask = null;
        for (Player player : Bukkit.getOnlinePlayers()) PlatformScheduler.runEntity(player,
                () -> PlatformText.playerListFooter(player, Component.empty()));
    }

    private boolean disabled() {
        return !plugin.getConfig().getBoolean("gamerules.enabled", true);
    }

    private void apply(World world) {
        if (disabled()) return;
        rules.forEach((key, managed) -> {
            boolean value = plugin.getConfig()
                    .getBoolean("gamerules.rules." + key, managed.defaultValue());
            if (!Boolean.valueOf(value).equals(world.getGameRuleValue(managed.rule()))) {
                world.setGameRule(managed.rule(), value);
            }
        });
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        apply(event.getWorld());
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
        pingTask = PlatformScheduler.runGlobalTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                PlatformScheduler.runEntity(player, () -> PlatformText.playerListFooter(player,
                        MiniMessage.miniMessage().deserialize(
                                format.replace("{ping}", String.valueOf(PlatformText.ping(player))))));
            }
        }, 20L, 40L);
    }
}
