package io.github.lumpq.darkforest.enhance;

import io.github.lumpq.darkforest.common.CommonConfig;
import io.github.lumpq.darkforest.common.Feedback;
import io.github.lumpq.darkforest.config.ConfigFiles;
import io.github.lumpq.darkforest.config.CostFiles;
import io.github.lumpq.darkforest.enhance.cost.CostConfig;
import io.github.lumpq.darkforest.enhance.lore.LoreRenderer;
import io.github.lumpq.darkforest.adapter.PaperAdapters;
import io.github.lumpq.darkforest.util.ItemUtil;
import io.github.lumpq.darkforest.scheduler.Schedular;
import io.github.lumpq.darkforest.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 강화 시스템의 중심 유틸: 설정 로드, 강화 단계/lore, 확률, 메시지/사운드/이펙트, 기록 */
public class EnhanceRuntime {
    public enum Result {
        SUCCESS, FAIL, DOWN, DESTROY;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final String ENHANCE_FILE = "enhance/enhance.yml";
    private static final String LOG_FILE = "enhance/enhance-log.txt";

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static Plugin plugin;
    private static EnhanceConfig cfg;
    private static CostConfig costs = CostConfig.EMPTY;
    private static NamespacedKey LEVEL_KEY;
    private static NamespacedKey LINE_KEY;   // 우리가 추가한 lore 블록(줄마다 평문, \n 으로 연결)을 기억해서 나중에 정확히 지움
    private static NamespacedKey HASH_KEY;   // lore 블록 전체(번역/색/인자 포함)의 지문: 설정 변경으로 내용이 달라졌는지 확인
    private static NamespacedKey HIDE_KEY;   // 우리가 HIDE_ATTRIBUTES 플래그를 붙였는지 (minecraft 표시 모드)

    protected EnhanceRuntime() {}

    public static void init(Plugin p) {
        plugin = p;
        LEVEL_KEY = new NamespacedKey(p, "enhance_level");
        LINE_KEY = new NamespacedKey(p, "enhance_line");
        HASH_KEY = new NamespacedKey(p, "enhance_hash");
        HIDE_KEY = new NamespacedKey(p, "enhance_hide");
        reload();
    }

    /** 강화 설정과 공용 비용/아이템 파일을 다시 읽습니다. */
    public static void reload() {
        YamlConfiguration enhance;
        try {
            enhance = ConfigFiles.loadFeature((JavaPlugin) plugin, ENHANCE_FILE, Map.of(
                    "enhance/presentation.yml", List.of("display", "lore", "preview"),
                    "enhance/gui.yml", List.of("gui"),
                    "enhance/feedback.yml", List.of("effects", "sounds", "messages")
            ));
        } catch (Exception e) {
            throw new IllegalStateException("강화 설정 파일을 읽지 못했습니다.", e);
        }
        YamlConfiguration items = CostFiles.loadItems((JavaPlugin) plugin);
        cfg = EnhanceConfig.load(plugin.getLogger(), enhance, items);
        CommonConfig.reload();
    }

    /**
     * costs.yml 다시 읽기. 비용 종류(EnhanceApi.registerCostType)가 등록된 뒤에 호출해야 하며,
     * warn = true 면 알 수 없는 비용 종류/그룹 이름에 대한 경고도 출력
     */
    public static void reloadCosts(boolean warn) {
        try {
            YamlConfiguration yaml = CostFiles.loadCosts((JavaPlugin) plugin);
            YamlConfiguration items = CostFiles.loadItems((JavaPlugin) plugin);
            costs = CostConfig.load(plugin.getLogger(), yaml, items, warn);
            if (warn && cfg != null) {
                for (String g : costs.groupNames()) {
                    if (cfg.ruleByName(g) == null) {
                        plugin.getLogger().warning("[costs.yml] items.yml 에 없는 그룹 이름이 있습니다: " + g);
                    }
                }
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("costs.yml 로드 실패: " + e.getMessage());
        }
    }

    /** 파일이 없으면 jar 안의 기본 파일을 복사하고, 빠진 키는 jar의 기본값으로 대체 */
    private static YamlConfiguration loadYaml(String path) {
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) {
            try {
                File parent = file.getParentFile();
                if (parent != null) Files.createDirectories(parent.toPath());
                try (InputStream in = plugin.getResource(path)) {
                    if (in == null) throw new IOException("기본 설정 리소스가 없습니다: " + path);
                    Files.copy(in, file.toPath());
                }
            } catch (IOException e) {
                throw new IllegalStateException("설정 파일을 준비하지 못했습니다: " + path, e);
            }
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource(path)) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(
                        new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
        return yaml;
    }


    public static EnhanceConfig config() { return cfg; }
    public static CostConfig costs() { return costs; }

    /** 플러그인 네임스페이스의 키 (PDC 용) */
    public static NamespacedKey key(String name) { return new NamespacedKey(plugin, name); }

    /** config.yml 의 debug: true 일 때만 콘솔에 출력 */
    public static void debug(String message) {
        if (plugin.getConfig().getBoolean("debug", false)) plugin.getLogger().info("[debug] " + message);
    }

    // ------------------------------------------------------------ 아이템 / 레벨
    public static EnhanceConfig.Rule ruleOf(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        return cfg.ruleOf(item.getType());
    }

    public static boolean isEnhanceable(ItemStack item) { return ruleOf(item) != null; }

    public static int getLevel(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        Integer v = item.getItemMeta().getPersistentDataContainer()
                .get(LEVEL_KEY, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    /** 레벨 저장 + lore 블록 갱신 (기존 lore는 유지) */
    public static void setLevel(ItemStack item, int level) {
        EnhanceConfig.Rule rule = ruleOf(item);
        final int max = rule != null ? rule.maxLevel() : cfg.maxLevel();
        final int lv = Math.clamp(level, 0, max);
        final List<Component> block = lv <= 0 ? List.of()
                : rule != null ? LoreRenderer.build(rule, lv, item)
                : List.of(levelLine(lv, max));
        final boolean hide = lv > 0 && hideVanillaAttributes();

        ItemUtil.editMeta(item, meta -> {
            var pdc = meta.getPersistentDataContainer();
            String old = pdc.get(LINE_KEY, PersistentDataType.STRING);

            List<Component> lore = meta.hasLore() ? new ArrayList<>(TextUtil.lore(meta)) : new ArrayList<>();
            if (old != null && !old.isEmpty()) removeBlock(lore, old);

            if (lv <= 0) {
                pdc.remove(LEVEL_KEY);
                pdc.remove(LINE_KEY);
                pdc.remove(HASH_KEY);
            } else {
                pdc.set(LEVEL_KEY, PersistentDataType.INTEGER, lv);
                pdc.set(LINE_KEY, PersistentDataType.STRING, joinPlain(block));
                pdc.set(HASH_KEY, PersistentDataType.INTEGER, fingerprint(block, hide));
                if (cfg.lore().top()) lore.addAll(0, block); else lore.addAll(block);
            }
            TextUtil.lore(meta, lore.isEmpty() ? null : lore);

            // minecraft 표시 모드: 바닐라 속성 툴팁은 우리가 대신 그리므로 숨김 (우리가 붙인 플래그만 되돌림)
            if (hide) {
                if (!meta.hasItemFlag(ItemFlag.HIDE_ATTRIBUTES)) {
                    meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                    pdc.set(HIDE_KEY, PersistentDataType.BYTE, (byte) 1);
                }
            } else if (pdc.has(HIDE_KEY, PersistentDataType.BYTE)) {
                meta.removeItemFlags(ItemFlag.HIDE_ATTRIBUTES);
                pdc.remove(HIDE_KEY);
            }
        });
    }

    /** lore.stats.mode: minecraft 이고 hide-vanilla-tooltip 이 켜져 있어서 바닐라 속성 툴팁을 숨겨야 하는지 */
    private static boolean hideVanillaAttributes() {
        EnhanceConfig.LoreCfg l = cfg.lore();
        return l.enabled() && l.stats().enabled() && l.stats().vanilla().enabled()
                && l.stats().vanilla().hideVanillaTooltip();
    }

    /** lore 블록(번역 키/인자/색 포함)과 숨김 플래그 상태의 지문 */
    private static int fingerprint(List<Component> block, boolean hide) {
        int h = hide ? 1 : 0;
        for (Component c : block) h = h * 31 + MM.serialize(c).hashCode();
        return h;
    }

    /** 이 아이템의 lore 를 현재 설정으로 다시 만든다. 바뀌었으면 true */
    public static boolean refresh(ItemStack item) {
        EnhanceConfig.Rule rule = ruleOf(item);
        if (rule == null) return false;
        int lv = getLevel(item);
        if (lv <= 0) return false;
        int clamped = Math.min(lv, rule.maxLevel());
        List<Component> block = LoreRenderer.build(rule, clamped, item);
        var pdc = item.getItemMeta().getPersistentDataContainer();
        String stored = pdc.get(LINE_KEY, PersistentDataType.STRING);
        Integer storedHash = pdc.get(HASH_KEY, PersistentDataType.INTEGER);
        if (clamped == lv && joinPlain(block).equals(stored)
                && storedHash != null && storedHash == fingerprint(block, hideVanillaAttributes())) {
            return false;
        }
        setLevel(item, lv);
        return true;
    }

    /**
     * 플레이어 인벤토리(장비 포함)의 강화 아이템 lore 를 갱신. 바뀐 개수를 반환
     */
    public static void refreshInventory(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && refresh(it)) {
                inv.setItem(i, it);
            }
        }
    }

    private static String joinPlain(List<Component> lines) {
        return lines.stream().map(PLAIN::serialize).collect(Collectors.joining("\n"));
    }

    /** 저장해 둔 블록과 같은 줄들이 연속으로 있으면 통째로 제거, 없으면 비어 있지 않은 같은 줄만 제거 */
    private static void removeBlock(List<Component> lore, String stored) {
        List<String> old = List.of(stored.split("\n", -1));
        List<String> plain = new ArrayList<>(lore.size());
        for (Component c : lore) plain.add(PLAIN.serialize(c));
        int idx = Collections.indexOfSubList(plain, old);
        if (idx >= 0) {
            for (int i = 0; i < old.size(); i++) lore.remove(idx);
            return;
        }
        Set<String> set = new HashSet<>(old);
        set.remove("");
        lore.removeIf(c -> set.contains(PLAIN.serialize(c)));
    }

    /** display 설정(별/숫자)으로 만든 레벨 줄 */
    public static Component levelLine(int lv, int max) {
        EnhanceConfig.DisplayCfg d = cfg.display();
        int shown = Math.min(lv, max);
        String s;
        if (d.mode() == EnhanceConfig.Mode.STAR) {
            s = d.starFilled().repeat(shown)
                    + (d.showEmpty() ? d.starEmpty().repeat(Math.max(0, max - shown)) : "");
        } else {
            s = d.numberFormat();
        }
        return mm(s, Placeholder.unparsed("level", String.valueOf(lv)),
                Placeholder.unparsed("max", String.valueOf(max)));
    }

    /** 최대 강화 달성 시: 이름 변경(선택) + 전체 메시지/사운드(선택) + 번개/파티클 연출. 인벤토리에 다시 넣기 전에 호출 */
    public static void onMaxLevel(Player p, ItemStack item, int level, int max, Location block) {
        EnhanceConfig.Legendary lg = cfg.legendary();
        Component baseName = CommonConfig.itemName(item);
        if (lg.renameOn()) {
            TagResolver res = placeholders(p, item, level, level - 1, max, null);
            ItemUtil.editMeta(item, m -> TextUtil.displayName(m, mm(lg.renameText(), res)));
        }
        if (lg.broadcastOn()) {
            TagResolver res = TagResolver.resolver(placeholders(p, item, level, level - 1, max, null),
                    Placeholder.component("base", baseName));
            TextUtil.broadcast(mm(lg.broadcastText(), res));
            EnhanceConfig.SoundCfg s = lg.broadcastSound();
            if (s != null) {
                TextUtil.broadcastSound(s.key(), s.volume(), s.pitch());
            }
        }
        if (lg.lightning() && CommonConfig.effectsEnabled()) {
            p.getWorld().strikeLightningEffect(CommonConfig.effectLocation(p, block).subtract(0, 1.0, 0));
        }
        playEffect(p, "legendary", block);
    }

    // ------------------------------------------------------------ 확률
    public static EnhanceConfig.Chance chance(EnhanceConfig.Rule rule, int target) {
        return cfg.chanceFor(rule, target);
    }

    public static Result roll(EnhanceConfig.Chance c) {
        double r = ThreadLocalRandom.current().nextDouble() * 100.0;
        if (r < c.success()) return Result.SUCCESS;
        r -= c.success();
        if (r < c.down()) return Result.DOWN;
        r -= c.down();
        if (r < c.destroy()) return Result.DESTROY;
        return Result.FAIL;
    }

    /**
     * 결과에 맞는 메시지 키. 실패 시 하락(down-on-fail)/파괴(destroy-on-fail)가 100% 인 단계에서는
     * messages.down-guaranteed / destroy-guaranteed 가 정의돼 있으면 그 메시지를 사용
     */
    public static String messageKey(Result r, EnhanceConfig.Chance c) {
        if (r == Result.DOWN && c.downOnFail() >= 100 - 1e-9 && cfg.messages().containsKey("down-guaranteed")) {
            return "down-guaranteed";
        }
        if (r == Result.DESTROY && c.destroyOnFail() >= 100 - 1e-9 && cfg.messages().containsKey("destroy-guaranteed")) {
            return "destroy-guaranteed";
        }
        return r.key();
    }

    // ------------------------------------------------------------ 텍스트 / 메시지 / 사운드 / 이펙트
    public static Component mm(String s, TagResolver... resolvers) {
        return MM.deserialize(s, resolvers).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** item, chance 는 null 가능 */
    public static TagResolver placeholders(Player p, ItemStack item, int level, int prev, int max,
                                           EnhanceConfig.Chance c) {
        List<TagResolver> l = new ArrayList<>();
        l.add(Placeholder.unparsed("player", p.getName()));
        l.add(item != null ? Placeholder.component("item", CommonConfig.itemName(item))
                : Placeholder.unparsed("item", ""));
        l.add(Placeholder.unparsed("level", String.valueOf(level)));
        l.add(Placeholder.unparsed("prev", String.valueOf(prev)));
        l.add(Placeholder.unparsed("next", String.valueOf(level + 1)));
        l.add(Placeholder.unparsed("max", String.valueOf(max)));
        if (c != null) {
            l.add(Placeholder.unparsed("success", fmt(c.success())));
            l.add(Placeholder.unparsed("down", fmt(c.down())));
            l.add(Placeholder.unparsed("destroy", fmt(c.destroy())));
            l.add(Placeholder.unparsed("fail", fmt(c.fail())));
            l.add(Placeholder.unparsed("down-on-fail", fmt(c.downOnFail())));
            l.add(Placeholder.unparsed("destroy-on-fail", fmt(c.destroyOnFail())));
        }
        return TagResolver.resolver(l);
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }

    public static void send(Player p, String key, TagResolver res, int level) {
        EnhanceConfig.Msg m = cfg.messages().get(key);
        if (m == null) return;
        if (m.chat() != null) TextUtil.send(p, mm(m.chat(), res));
        if (m.actionbar() != null) TextUtil.actionBar(p, mm(m.actionbar(), res));
        if (m.title() != null || m.subtitle() != null) {
            TextUtil.showTitle(p,
                    m.title() != null ? mm(m.title(), res) : Component.empty(),
                    m.subtitle() != null ? mm(m.subtitle(), res) : Component.empty(), 10, 70, 20);
        }
        // 확정 파괴 메시지에 broadcast 가 없으면 destroy 의 방송 설정을 사용
        EnhanceConfig.Msg b = m;
        if (m.broadcast() == null && key.equals("destroy-guaranteed")) b = cfg.messages().get("destroy");
        if (b != null && b.broadcast() != null && level >= b.broadcastMinLevel()) {
            TextUtil.broadcast(mm(b.broadcast(), res));
        }
    }

    public static void play(Player p, String key) {
        if (!cfg.sounds().containsKey(key)) {   // enhance.yml 에 없는 키는 공용 feedback.yml 값
            Feedback.play(p, CommonConfig.sound(key));
            return;
        }
        EnhanceConfig.SoundCfg s = cfg.sounds().get(key);
        if (s == null) return;
        TextUtil.playSound(p, s.key(), s.volume(), s.pitch());
    }

    /** enhance.yml effects 의 파티클을 표시 (위치는 feedback.yml effects.origin, 잘못된 이름이면 무시) */
    public static void playEffect(Player p, String key, Location block) {
        if (!CommonConfig.effectsEnabled()) return;
        EnhanceConfig.ParticleCfg pc = cfg.effects().get(key);
        if (pc == null) return;
        try {
            Particle particle = PaperAdapters.current().registry().particle(NamespacedKey.minecraft(pc.name()));
            if (particle == null) return;
            Location loc = CommonConfig.effectLocation(p, block);
            p.getWorld().spawnParticle(particle, loc, pc.count(), pc.spread(), pc.spread(), pc.spread(), pc.speed());
        } catch (RuntimeException ignored) { }
    }

    /** config.yml logging.enhance-results: true 일 때 enhance/enhance-log.txt 에 한 줄 기록 (비동기) */
    public static void logEnhance(Player p, ItemStack item, int from, int to, Result result, boolean protectedUsed) {
        if (!plugin.getConfig().getBoolean("logging.enhance-results", false)) return;

        String line = String.format("%s | %s (%s) | %s | %d -> %d | %s%s%n",
                LocalDateTime.now().format(TS), p.getName(), p.getUniqueId(), item.getType(), from, to,
                result, protectedUsed ? " (protected)" : "");

        File file = new File(plugin.getDataFolder(), LOG_FILE);
        long maxBytes = Math.clamp(plugin.getConfig().getLong("logging.max-size-mb", 10L), 1L, 1024L)
                * 1024L * 1024L;
        int maxFiles = Math.clamp(plugin.getConfig().getInt("logging.max-files", 5), 0, 100);

        Schedular.runAsync(plugin, () -> {
            try {
                EnhanceLogWriter.append(file.toPath(), line, maxBytes, maxFiles);
            } catch (IOException e) {
                plugin.getLogger().warning("강화 기록을 저장하지 못했습니다: " + e.getMessage());
            }
        });
    }
}
