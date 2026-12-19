package io.github.lumpq.darkforest.common;

import io.github.lumpq.darkforest.adapter.PaperAdapters;
import io.github.lumpq.darkforest.util.TextUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/** common.yml: 강화와 랜덤 인챈트가 함께 쓰는 설정 */
@SuppressWarnings("PatternValidation")
public final class CommonConfig {
    private static final String FILE = "common.yml";

    private static volatile boolean effects;
    private static volatile boolean blockOrigin;
    private static volatile boolean itemHover = true;
    private static volatile Map<String, Feedback.SoundCfg> sounds = Map.of();
    private static volatile ConfigurationSection costLines;

    private CommonConfig() {}

    public static void reload() {
        YamlConfiguration yaml = Common.loadYaml(FILE);
        effects = yaml.getBoolean("effects.enabled", false);
        blockOrigin = "block".equalsIgnoreCase(yaml.getString("effects.origin", "player"));
        itemHover = yaml.getBoolean("item-hover.enabled", true);
        sounds = Feedback.parseSounds(yaml.getConfigurationSection("sounds"), Common.plugin().getLogger(), FILE);
        costLines = yaml.getConfigurationSection("cost-lines");
    }

    public static boolean effectsEnabled() { return effects; }

    public static Feedback.SoundCfg sound(String key) { return sounds.get(key); }

    /** 연출 위치. block 설정이고 사용한 블록이 같은 월드에 있으면 블록 위, 아니면 플레이어 위치 */
    public static Location effectLocation(Player p, Location block) {
        if (blockOrigin && block != null && p.getWorld().equals(block.getWorld())) {
            return block.clone().add(0.5, 1.2, 0.5);
        }
        return p.getLocation().add(0, 1.0, 0);
    }

    /** 아이템 이름. item-hover 가 켜져 있으면 마우스를 올렸을 때 아이템 정보를 보여줌 */
    public static Component itemName(ItemStack item) {
        Component name = TextUtil.effectiveName(item);
        return itemHover && !item.getType().isAir()
                ? name.hoverEvent(HoverEvent.showItem(
                        Key.key(PaperAdapters.current().registry().materialKey(item.getType()).toString()),
                        item.getAmount()))
                : name;
    }

    /** common.yml 의 cost-lines 위에 각 파일의 lines 를 덮어쓴 설정 */
    public static ConfigurationSection costLines(ConfigurationSection own) {
        MemoryConfiguration out = new MemoryConfiguration();
        for (String key : List.of("header", "format", "free", "status-ok", "status-no")) {
            Object value = own != null ? own.get(key) : null;
            if (value == null && costLines != null) value = costLines.get(key);
            if (value != null) out.set(key, value);
        }
        return out;
    }
}
