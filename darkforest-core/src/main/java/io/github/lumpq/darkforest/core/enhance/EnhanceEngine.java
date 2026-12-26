package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.CommonConfig;
import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.config.Configs;
import io.github.lumpq.darkforest.core.enhance.cost.CostConfig;
import io.github.lumpq.darkforest.core.enhance.lore.LoreRenderer;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.rune.RuneService;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.enhance.EnhanceChance;
import io.github.lumpq.darkforest.enhance.EnhanceResult;
import io.github.lumpq.snowlib.item.SnowItem;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/** 강화 시스템의 중심 유틸: 설정 로드, 강화 단계/lore, 확률, 메시지/사운드/이펙트, 기록 */
@SuppressWarnings("unused")
public final class EnhanceEngine {
    private static final String ENHANCE_FILE = "enhance.yml";
    private static final String LOG_FILE = "enhance/enhance-log.txt";

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private volatile EnhanceConfig config;
    private volatile CostConfig costs = CostConfig.EMPTY;
    private final NamespacedKey LEVEL_KEY;
    private final NamespacedKey LINE_KEY;   // 우리가 추가한 lore 블록(줄마다 평문, \n 으로 연결)을 기억해서 나중에 정확히 지움
    private final NamespacedKey HASH_KEY;   // lore 블록 전체(번역/색/인자 포함)의 지문: 설정 변경으로 내용이 달라졌는지 확인
    private final NamespacedKey HIDE_KEY;   // 우리가 HIDE_ATTRIBUTES 플래그를 붙였는지 (minecraft 표시 모드)

    public EnhanceEngine(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        LEVEL_KEY = new NamespacedKey(plugin, "enhance_level");
        LINE_KEY = new NamespacedKey(plugin, "enhance_line");
        HASH_KEY = new NamespacedKey(plugin, "enhance_hash");
        HIDE_KEY = new NamespacedKey(plugin, "enhance_hide");
    }

    public void init() {
        reload();
    }

    /** 강화 설정과 공용 비용/아이템 파일을 다시 읽습니다. */
    public void reload() {
        YamlConfiguration enhance;
        try {
            enhance = darkforest.configs().load(ENHANCE_FILE);
        } catch (Exception e) {
            throw new IllegalStateException("강화 설정 파일을 읽지 못했습니다.", e);
        }
        YamlConfiguration items = darkforest.configs().load("items.yml");
        config = EnhanceConfig.load(plugin.getLogger(), enhance, items);
        darkforest.commonConfig().reload();
    }

    /**
     * items.yml 다시 읽기. 비용 종류(CostRegistry.register)가 등록된 뒤에 호출해야 하며,
     * warn = true 면 알 수 없는 비용 종류/그룹 이름에 대한 경고도 출력
     */
    public void reloadCosts(boolean warn) {
        try {
            YamlConfiguration items = darkforest.configs().load("items.yml");
            // 파일런이 생기기 전에 만든 items.yml 에서도 지급과 제작이 되도록 기본 정의를 사용
            if (!items.isSet("custom.pylon") && items.getDefaults() != null) items.set("custom.pylon", items.getDefaults().getConfigurationSection("custom.pylon"));
            CostConfig loaded = CostConfig.load(plugin.getLogger(), Configs.section(items, "costs"), items, warn,
                    darkforest.commonConfig(), darkforest.common(), darkforest.costs(), darkforest.textures().enabled());
            costs = loaded;
            if (warn && config != null) {
                for (String g : loaded.groupNames()) {
                    if (config.ruleByName(g) == null) {
                        plugin.getLogger().warning("[items.yml] costs 에 정의되지 않은 그룹 이름이 있습니다: " + g);
                    }
                }
            }
        } catch (RuntimeException e) {
            plugin.getLogger().warning("items.yml 의 비용 설정 로드 실패: " + e.getMessage());
        }
    }


    public EnhanceConfig config() { return config; }
    public CostConfig costs() { return costs; }

    /** 플러그인 네임스페이스의 키 (PDC 용) */
    public NamespacedKey key(String name) { return new NamespacedKey(plugin, name); }

    /** config.yml 의 debug: true 일 때만 콘솔에 출력 */
    public void debug(String message) {
        if (plugin.getConfig().getBoolean("debug", false)) plugin.getLogger().info("[debug] " + message);
    }

    // ------------------------------------------------------------ 아이템 / 레벨
    public EnhanceConfig.Rule ruleOf(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        return config().ruleOf(item.getType());
    }

    public boolean isEnhanceable(ItemStack item) { return ruleOf(item) != null; }

    public int getLevel(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        Integer v = Objects.requireNonNull(item.getItemMeta()).getPersistentDataContainer()
                .get(LEVEL_KEY, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    /** 레벨 저장 + lore 블록 갱신 (기존 lore는 유지) */
    public void setLevel(ItemStack item, int level) {
        EnhanceConfig.Rule rule = ruleOf(item);
        final int max = rule != null ? rule.maxLevel() : config().maxLevel();
        final int lv = Math.clamp(level, 0, max);
        final List<String> block = lv <= 0 ? List.of()
                : rule != null ? LoreRenderer.build(this, rule, lv, item)
                : List.of(levelLine(lv, max));
        final boolean hide = lv > 0 && hideVanillaAttributes();

        String old = SnowItem.get(item, LINE_KEY, PersistentDataType.STRING);
        List<String> lore = ItemUtil.lore(item.getItemMeta());
        if (old != null && !old.isEmpty()) ItemUtil.removeBlock(lore, old);
        lore.addAll(config().lore().top() ? 0 : lore.size(), block);
        ItemUtil.lore(item, lore, meta -> {
            var pdc = meta.getPersistentDataContainer();
            if (lv <= 0) {
                pdc.remove(LEVEL_KEY);
                pdc.remove(LINE_KEY);
                pdc.remove(HASH_KEY);
            } else {
                pdc.set(LEVEL_KEY, PersistentDataType.INTEGER, lv);
                pdc.set(LINE_KEY, PersistentDataType.STRING, joinPlain(block));
                pdc.set(HASH_KEY, PersistentDataType.INTEGER, fingerprint(block, hide));
            }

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
        RuneService.settle(item);
    }

    /** lore.stats.mode: minecraft 이고 hide-vanilla-tooltip 이 켜져 있어서 바닐라 속성 툴팁을 숨겨야 하는지 */
    private boolean hideVanillaAttributes() {
        EnhanceConfig.LoreCfg l = config().lore();
        return l.enabled() && l.stats().enabled() && l.stats().vanilla().enabled()
                && l.stats().vanilla().hideVanillaTooltip();
    }

    /** lore 블록(번역 키/인자/색 포함)과 숨김 플래그 상태의 지문 */
    private static int fingerprint(List<String> block, boolean hide) {
        int h = hide ? 1 : 0;
        for (String c : block) h = h * 31 + c.hashCode();
        return h;
    }

    /** 이 아이템의 lore 를 현재 설정으로 다시 만든다. 바뀌었으면 true */
    public boolean refresh(ItemStack item) {
        EnhanceConfig.Rule rule = ruleOf(item);
        if (rule == null) return false;
        int lv = getLevel(item);
        if (lv <= 0) return false;
        int clamped = Math.min(lv, rule.maxLevel());
        List<String> block = LoreRenderer.build(this, rule, clamped, item);
        var pdc = Objects.requireNonNull(item.getItemMeta()).getPersistentDataContainer();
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
    public void refreshInventory(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && refresh(it)) {
                inv.setItem(i, it);
            }
        }
    }

    private static String joinPlain(List<String> lines) {
        return lines.stream().map(Mini::plain).collect(Collectors.joining("\n"));
    }

    /** display 설정(별/숫자)으로 만든 레벨 줄 */
    public String levelLine(int lv, int max) {
        EnhanceConfig.DisplayCfg d = config().display();
        int shown = Math.min(lv, max);
        String s;
        if (d.mode() == EnhanceConfig.Mode.STAR) {
            s = d.starFilled().repeat(shown)
                    + (d.showEmpty() ? d.starEmpty().repeat(Math.max(0, max - shown)) : "");
        } else {
            s = d.numberFormat();
        }
        return Mini.mm(s, Var.text("level", String.valueOf(lv)),
                Var.text("max", String.valueOf(max)));
    }

    /** 최대 강화 달성 시: 이름 변경(선택) + 전체 메시지/사운드(선택) + 번개/파티클 연출. 인벤토리에 다시 넣기 전에 호출 */
    public void onMaxLevel(Player p, ItemStack item, int level, int max, Location block) {
        EnhanceConfig.Legendary lg = config().legendary();
        CommonConfig commonConfig = darkforest.commonConfig();
        String baseName = commonConfig.itemName(item);
        if (lg.renameOn()) {
            Var res = placeholders(p, item, level, level - 1, max, null);
            ItemUtil.edit(item, snow -> snow.name(Mini.mm(lg.renameText(), res)));
        }
        if (lg.broadcastOn()) {
            Var res = Var.all(placeholders(p, item, level, level - 1, max, null),
                    Var.mini("base", baseName));
            TextUtil.broadcast(plugin, Mini.mm(lg.broadcastText(), res));
            EnhanceConfig.SoundCfg s = lg.broadcastSound();
            if (s != null) {
                TextUtil.broadcastSound(plugin, s.key(), s.volume(), s.pitch());
            }
        }
        if (lg.lightning() && commonConfig.effectsEnabled()) {
            p.getWorld().strikeLightningEffect(commonConfig.effectLocation(p, block).subtract(0, 1.0, 0));
        }
        playEffect(p, "legendary", block);
    }

    // ------------------------------------------------------------ 확률
    public EnhanceChance chance(EnhanceConfig.Rule rule, int target) {
        return config().chanceFor(rule, target);
    }

    /** 설정 파일에서 결과를 가리키는 이름 */
    public static String key(EnhanceResult result) { return result.name().toLowerCase(Locale.ROOT); }

    public static EnhanceResult roll(EnhanceChance c) {
        double r = ThreadLocalRandom.current().nextDouble() * 100.0;
        if (r < c.success()) return EnhanceResult.SUCCESS;
        r -= c.success();
        if (r < c.down()) return EnhanceResult.DOWN;
        r -= c.down();
        if (r < c.destroy()) return EnhanceResult.DESTROY;
        return EnhanceResult.FAIL;
    }

    /**
     * 결과에 맞는 메시지 키. 실패 시 하락(down-on-fail)/파괴(destroy-on-fail)가 100% 인 단계에서는
     * messages.down-guaranteed / destroy-guaranteed 가 정의돼 있으면 그 메시지를 사용
     */
    public String messageKey(EnhanceResult r, EnhanceChance c) {
        if (r == EnhanceResult.DOWN && c.downOnFail() >= 100 - 1e-9 && config().messages().containsKey("down-guaranteed")) {
            return "down-guaranteed";
        }
        if (r == EnhanceResult.DESTROY && c.destroyOnFail() >= 100 - 1e-9 && config().messages().containsKey("destroy-guaranteed")) {
            return "destroy-guaranteed";
        }
        return key(r);
    }

    // ------------------------------------------------------------ 텍스트 / 메시지 / 사운드 / 이펙트
    /** item, chance 는 null 가능 */
    public Var placeholders(Player p, ItemStack item, int level, int prev, int max,
                                           EnhanceChance c) {
        List<Var> l = new ArrayList<>();
        l.add(Var.text("player", p.getName()));
        l.add(item != null ? Var.mini("item", darkforest.commonConfig().itemName(item))
                : Var.text("item", ""));
        l.add(Var.text("level", String.valueOf(level)));
        l.add(Var.text("prev", String.valueOf(prev)));
        l.add(Var.text("next", String.valueOf(level + 1)));
        l.add(Var.text("max", String.valueOf(max)));
        if (c != null) {
            l.add(Var.text("success", fmt(c.success())));
            l.add(Var.text("down", fmt(c.down())));
            l.add(Var.text("destroy", fmt(c.destroy())));
            l.add(Var.text("fail", fmt(c.fail())));
            l.add(Var.text("down-on-fail", fmt(c.downOnFail())));
            l.add(Var.text("destroy-on-fail", fmt(c.destroyOnFail())));
        }
        return Var.all(l);
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.2f", d);
    }

    public void send(Player p, String key, Var res, int level) {
        EnhanceConfig.Msg m = config().messages().get(key);
        if (m == null) return;
        if (m.chat() != null) TextUtil.send(p, Mini.mm(m.chat(), res));
        if (m.actionbar() != null) TextUtil.actionBar(p, Mini.mm(m.actionbar(), res));
        if (m.title() != null || m.subtitle() != null) {
            TextUtil.showTitle(p,
                    m.title() != null ? Mini.mm(m.title(), res) : "",
                    m.subtitle() != null ? Mini.mm(m.subtitle(), res) : "", 10, 70, 20);
        }
        // 확정 파괴 메시지에 broadcast 가 없으면 destroy 의 방송 설정을 사용
        EnhanceConfig.Msg b = m;
        if (m.broadcast() == null && key.equals("destroy-guaranteed")) b = config().messages().get("destroy");
        if (b != null && b.broadcast() != null && level >= b.broadcastMinLevel()) {
            TextUtil.broadcast(plugin, Mini.mm(b.broadcast(), res));
        }
    }

    public void play(Player p, String key) {
        if (!config().sounds().containsKey(key)) {   // enhance.yml 에 없는 키는 공용 config.yml 값
            Feedback.play(p, darkforest.commonConfig().sound(key));
            return;
        }
        EnhanceConfig.SoundCfg s = config().sounds().get(key);
        if (s == null) return;
        TextUtil.playSound(p, s.key(), s.volume(), s.pitch());
    }

    /** enhance.yml effects 의 파티클을 표시 (위치는 config.yml effects.origin, 잘못된 이름이면 무시) */
    public void playEffect(Player p, String key, Location block) {
        CommonConfig commonConfig = darkforest.commonConfig();
        if (!commonConfig.effectsEnabled()) return;
        EnhanceConfig.ParticleCfg pc = config().effects().get(key);
        if (pc == null) return;
        try {
            Particle particle = Registry.PARTICLE_TYPE.get(NamespacedKey.minecraft(pc.name()));
            if (particle == null) return;
            Location loc = commonConfig.effectLocation(p, block);
            p.getWorld().spawnParticle(particle, loc, pc.count(), pc.spread(), pc.spread(), pc.spread(), pc.speed());
        } catch (RuntimeException ignored) { }
    }

    /** config.yml logging.enhance-results: true 일 때 enhance/enhance-log.txt 에 한 줄 기록 (비동기) */
    public void logEnhance(Player p, ItemStack item, int from, int to, EnhanceResult result, boolean protectedUsed) {
        if (!plugin.getConfig().getBoolean("logging.enhance-results", false)) return;

        String line = String.format("%s | %s (%s) | %s | %d -> %d | %s%s%n",
                LocalDateTime.now().format(TS), p.getName(), p.getUniqueId(), item.getType(), from, to,
                result, protectedUsed ? " (protected)" : "");

        File file = new File(plugin.getDataFolder(), LOG_FILE);
        long maxBytes = Math.clamp(plugin.getConfig().getLong("logging.max-size-mb", 10L), 1L, 1024L)
                * 1024L * 1024L;
        int maxFiles = Math.clamp(plugin.getConfig().getInt("logging.max-files", 5), 0, 100);

        Scheduler.runAsync(plugin, () -> {
            try {
                EnhanceLogWriter.append(file.toPath(), line, maxBytes, maxFiles);
            } catch (IOException e) {
                plugin.getLogger().warning("강화 기록을 저장하지 못했습니다: " + e.getMessage());
            }
        });
    }
}
