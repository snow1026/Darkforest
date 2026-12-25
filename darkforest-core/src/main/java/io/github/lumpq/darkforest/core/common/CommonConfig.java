package io.github.lumpq.darkforest.core.common;

import io.github.lumpq.darkforest.core.config.ManagedConfigs;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Map;

/** 공용 이펙트·사운드·아이템 표시 설정 */
public final class CommonConfig {
    private static final String FILE = "feedback.yml";

    private final Plugin plugin;
    private final ManagedConfigs configFiles;
    private volatile boolean effects;
    private volatile boolean blockOrigin;
    private volatile boolean itemHover = true;
    private volatile Map<String, Feedback.SoundCfg> sounds = Map.of();
    private volatile ConfigurationSection costLines;

    public CommonConfig(Plugin plugin) {
        this.plugin = plugin;
        this.configFiles = new ManagedConfigs(plugin);
    }

    public void reload() {
        configFiles.reload(FILE, this::loadFeedback);
        configFiles.reload("costs.yml", this::loadCosts);
    }

    private void loadFeedback(YamlConfiguration yaml) {
        effects = yaml.getBoolean("effects.enabled", false);
        blockOrigin = "block".equalsIgnoreCase(yaml.getString("effects.origin", "player"));
        itemHover = yaml.getBoolean("item-hover.enabled", true);
        sounds = Feedback.parseSounds(yaml.getConfigurationSection("sounds"), plugin.getLogger(), FILE);
    }

    private void loadCosts(YamlConfiguration yaml) {
        costLines = yaml.getConfigurationSection("display");
    }

    public boolean effectsEnabled() { return effects; }

    public Feedback.SoundCfg sound(String key) { return sounds.get(key); }

    /** 연출 위치. block 설정이고 사용한 블록이 같은 월드에 있으면 블록 위, 아니면 플레이어 위치 */
    public Location effectLocation(Player p, Location block) {
        if (blockOrigin && block != null && p.getWorld().equals(block.getWorld())) {
            return block.clone().add(0.5, 1.2, 0.5);
        }
        return p.getLocation().add(0, 1.0, 0);
    }

    /** 아이템 이름. item-hover 가 켜져 있으면 마우스를 올렸을 때 아이템 정보를 보여줌 */
    public Component itemName(ItemStack item) {
        Component name = TextUtil.effectiveName(item);
        return itemHover && !item.getType().isAir()
                ? name.hoverEvent(item.asHoverEvent())
                : name;
    }

    /** costs.yml 의 공용 display 설정 위에 기능별 lines 를 덮어쓴 설정 */
    public ConfigurationSection costLines(ConfigurationSection own) {
        MemoryConfiguration out = new MemoryConfiguration();
        for (String key : List.of("header", "format", "free", "status-ok", "status-no")) {
            Object value = own != null ? own.get(key) : null;
            if (value == null && costLines != null) value = costLines.get(key);
            if (value != null) out.set(key, value);
        }
        return out;
    }

}
