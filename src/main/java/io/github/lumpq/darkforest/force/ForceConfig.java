package io.github.lumpq.darkforest.force;

import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** force/force.yml + force/items.yml 을 읽은 결과 (불변). 설정을 다시 읽으면 새 객체로 교체됩니다. */
@SuppressWarnings("PatternValidation")
public final class ForceConfig {

    public enum Mode { STAR, NUMBER }

    /**
     * 한 번의 강화 시도 확률. success/down/destroy 는 "전체 시도 중" 절대 확률(%)이고, fail() 은 나머지(실패, 단계 유지).
     * downOnFail / destroyOnFail 은 "실패했을 때" 하락/파괴로 이어질 조건부 확률(%) - 안내 문구와 메시지 선택에 사용
     */
    public record Chance(double success, double down, double destroy, double downOnFail, double destroyOnFail) {
        public static final Chance ALWAYS = new Chance(100, 0, 0, 0, 0);
        public double fail() { return Math.max(0, 100 - success - down - destroy); }
    }

    private record Range(int min, int max, Chance chance) {}

    public static final class ChanceTable {
        private final List<Range> ranges = new ArrayList<>();
        Chance find(int target) {
            for (Range r : ranges) if (target >= r.min() && target <= r.max()) return r.chance();
            return null;
        }
    }

    /** 강화 가능 아이템 그룹 (items.yml 의 한 항목) */
    public record Rule(String name, List<Pattern> patterns, List<Pattern> excludes, int maxLevel, ChanceTable table) {
        public boolean matches(Material m) {
            String n = m.name();
            boolean hit = false;
            for (Pattern p : patterns) {
                if (p.matcher(n).matches()) { hit = true; break; }
            }
            if (!hit) return false;
            for (Pattern p : excludes) if (p.matcher(n).matches()) return false;
            return true;
        }
    }

    public record DisplayCfg(Mode mode, boolean top, String starFilled, String starEmpty,
                             boolean showEmpty, String numberFormat) {}
    public record SoundCfg(Key key, float volume, float pitch) {}
    public record ParticleCfg(String name, int count, double spread, double speed) {}
    public record Msg(String chat, String actionbar, String title, String subtitle,
                      String broadcast, int broadcastMinLevel) {}
    public record Legendary(boolean broadcastOn, String broadcastText, SoundCfg broadcastSound,
                            boolean lightning, boolean renameOn, String renameText) {}

    /** 강화 창을 사용할 수 있는 월드 제한 */
    public record Worlds(String mode, Set<String> list) {
        public boolean allows(String world) {
            String w = world.toLowerCase(Locale.ROOT);
            return switch (mode) {
                case "whitelist" -> list.contains(w);
                case "blacklist" -> !list.contains(w);
                default -> true;
            };
        }
    }

    /** hideTooltip: true 면 마우스를 올려도 아이템 이름/lore 툴팁이 전혀 표시되지 않음 (필러 유리판 등에 사용) */
    public record GuiItem(Material material, String name, List<String> lore, boolean hideTooltip) {}
    public record Deco(List<Integer> slots, GuiItem item) {}

    /** 아이콘 한 개(안내 아이콘 / 모루 아이콘): 표시 여부, 위치, 클릭 시 강화 여부, 상태별 아이템 */
    public record Panel(boolean enabled, int slot, boolean clickEnhance, GuiItem empty, GuiItem ready, GuiItem max) {}

    /** 강화 칸 아이템(복제본) lore 에 붙는 강화 정보 */
    public record TargetInfo(boolean enabled, boolean top, String separator, List<String> lines, List<String> maxLines) {}

    public record Gui(String title, int rows, boolean openOnAnvil, String permission, int clickCooldown,
                      int targetSlot, boolean targetClickEnhance,
                      GuiItem filler, List<Deco> decorations, GuiItem targetEmpty,
                      TargetInfo targetInfo, Panel info, Panel anvil, Design design) {
        public int size() { return rows * 9; }
    }

    /** force.yml 의 preview 섹션 */
    public record PreviewCfg(boolean hideZeroChances, String success, String fail, String down, String destroy,
                             String downGuaranteed, String destroyGuaranteed, String statLine, boolean statShowUnchanged,
                             boolean skillEnabled, String skillLine, String skillActiveLine,
                             boolean skillShowActive, boolean skillShowDescription) {}

    /** force.yml 의 lore 섹션 */
    public record LoreCfg(boolean enabled, boolean top, boolean refreshOnGuiOpen, boolean refreshOnJoin,
                          List<String> layout, String separator, Stats stats, Skills skills) {
        public record Stats(boolean enabled, String header, String line, String lockedLine,
                            boolean showLocked, boolean showZero, List<String> order,
                            String nameColor, String valueColor, VanillaCfg vanilla) {}
        public record Skills(boolean enabled, String header, String line, String lockedLine,
                             boolean showLocked, boolean showDescription, boolean lockedShowDescription,
                             String descriptionLine, List<String> order, String color) {}
    }

    /** lore.stats.mode: minecraft 설정 (바닐라 속성 툴팁 모양으로 표시) */
    public record VanillaCfg(boolean enabled, boolean includeEnchantments, boolean hideVanillaTooltip,
                             boolean extraLines, boolean blankLine,
                             String headerColor, String baseColor, String plusColor, String minusColor) {}

    /** gui.design: 리소스팩 배경 (pack/ui/force/<name>.png) */
    public record Design(boolean enable, String name, boolean showTitle, int xOffset, boolean onlyWithPack) {}

    private static final Rule NONE = new Rule("", List.of(), List.of(), 0, new ChanceTable());

    private final int maxLevel;
    private final ChanceTable globalChances;
    private final List<Rule> rules;
    private final Map<Material, Rule> ruleCache = new ConcurrentHashMap<>();
    private final DisplayCfg display;
    private final Gui gui;
    private final Legendary legendary;
    private final Worlds worlds;
    private final LoreCfg lore;
    private final PreviewCfg preview;
    private final int statTickInterval;
    private final Map<String, SoundCfg> sounds;
    private final Map<String, ParticleCfg> effects;
    private final Map<String, Msg> messages;

    private ForceConfig(int maxLevel, ChanceTable globalChances, List<Rule> rules, DisplayCfg display, Gui gui,
                        Legendary legendary, Worlds worlds, LoreCfg lore, PreviewCfg preview, int statTickInterval,
                        Map<String, SoundCfg> sounds, Map<String, ParticleCfg> effects, Map<String, Msg> messages) {
        this.maxLevel = maxLevel;
        this.globalChances = globalChances;
        this.rules = rules;
        this.display = display;
        this.gui = gui;
        this.legendary = legendary;
        this.worlds = worlds;
        this.lore = lore;
        this.preview = preview;
        this.statTickInterval = statTickInterval;
        this.sounds = sounds;
        this.effects = effects;
        this.messages = messages;
    }

    public int maxLevel() { return maxLevel; }
    public DisplayCfg display() { return display; }
    public Gui gui() { return gui; }
    public Legendary legendary() { return legendary; }
    public Worlds restrictions() { return worlds; }
    public LoreCfg lore() { return lore; }
    public PreviewCfg preview() { return preview; }
    public int statTickInterval() { return statTickInterval; }
    public Map<String, SoundCfg> sounds() { return sounds; }
    public Map<String, ParticleCfg> effects() { return effects; }
    public Map<String, Msg> messages() { return messages; }

    /** 재질이 속한 강화 그룹. 결과는 재질별로 캐시되어 매 틱 호출해도 가볍습니다. 없으면 null */
    public Rule ruleOf(Material m) {
        Rule r = ruleCache.computeIfAbsent(m, k -> {
            for (Rule x : rules) if (x.matches(k)) return x;
            return NONE;
        });
        return r == NONE ? null : r;
    }

    public Rule ruleByName(String name) {
        for (Rule r : rules) if (r.name().equals(name)) return r;
        return null;
    }

    /** 목표 단계(target)로 가는 확률: 그룹 설정 -> 전역 설정 -> 기본값(100% 성공) */
    public Chance chanceFor(Rule rule, int target) {
        Chance c = rule.table().find(target);
        if (c == null) c = globalChances.find(target);
        return c != null ? c : Chance.ALWAYS;
    }

    // ------------------------------------------------------------------ load
    /** @param cfg force/force.yml, @param items force/items.yml */
    public static ForceConfig load(Logger log, FileConfiguration cfg, FileConfiguration items) {
        int max = Math.max(1, cfg.getInt("max-level", 10));
        String chanceMode = cfg.getString("chance-mode", "on-fail");
        ChanceTable global = parseChances(cfg.getConfigurationSection("chances"), log, "force.yml chances", isOnFail(chanceMode));

        List<Rule> rules = new ArrayList<>();
        ConfigurationSection groups = items.getConfigurationSection("groups");
        if (groups != null) {
            for (String name : groups.getKeys(false)) {
                ConfigurationSection g = groups.getConfigurationSection(name);
                if (g == null || !g.getBoolean("enabled", true)) continue;
                List<Pattern> patterns = g.getStringList("match").stream().map(ForceConfig::glob).toList();
                if (patterns.isEmpty()) {
                    log.warning("[items.yml] '" + name + "' 그룹에 match 가 없습니다.");
                    continue;
                }
                List<Pattern> excludes = g.getStringList("exclude").stream().map(ForceConfig::glob).toList();
                rules.add(new Rule(name, patterns, excludes, Math.max(1, g.getInt("max-level", max)),
                        parseChances(g.getConfigurationSection("chances"), log, "items.yml " + name,
                                isOnFail(g.getString("chance-mode", chanceMode)))));
            }
        }
        if (rules.isEmpty()) log.warning("[items.yml] 강화 가능한 그룹이 하나도 없습니다.");

        // display
        ConfigurationSection d = sec(cfg, "display");
        ConfigurationSection star = sec(d, "star");
        ConfigurationSection number = sec(d, "number");
        DisplayCfg display = new DisplayCfg(
                "number".equalsIgnoreCase(d.getString("mode", "star")) ? Mode.NUMBER : Mode.STAR,
                !"bottom".equalsIgnoreCase(d.getString("position", "top")),
                star.getString("filled", "<yellow>★</yellow>"),
                star.getString("empty", "<dark_gray>☆</dark_gray>"),
                star.getBoolean("show-empty", true),
                number.getString("format", "<gold>+<level>강</gold>"));

        // gui
        ConfigurationSection g = sec(cfg, "gui");
        int rows = Math.clamp(g.getInt("rows", 3), 1, 6);
        int size = rows * 9;
        int target = slot(g.getInt("target-slot", size / 2), size, size / 2, log, "gui.target-slot");

        ConfigurationSection f = g.getConfigurationSection("filler");
        GuiItem filler = (f != null && f.getBoolean("enabled", true))
                ? parseItem(f, Material.GRAY_STAINED_GLASS_PANE, log, true) : null;

        List<Deco> decos = new ArrayList<>();
        ConfigurationSection ds = sec(g, "decorations");
        for (String key : ds.getKeys(false)) {
            ConfigurationSection s = ds.getConfigurationSection(key);
            if (s == null) continue;
            List<Integer> slots = s.getIntegerList("slots").stream()
                    .filter(i -> i >= 0 && i < size).toList();
            decos.add(new Deco(slots, parseItem(s, Material.BLACK_STAINED_GLASS_PANE, log, true)));
        }

        ConfigurationSection ti = sec(g, "target-info");
        TargetInfo targetInfo = new TargetInfo(
                ti.getBoolean("enabled", true),
                "top".equalsIgnoreCase(ti.getString("position", "bottom")),
                ti.getString("separator", " "),
                ti.isList("lines") ? ti.getStringList("lines")
                        : List.of("<chances>", "<stats>", "<skills>", "<costs>", "<protections>"),
                ti.isList("max-lines") ? ti.getStringList("max-lines") : List.of());

        // info 는 예전 설정(gui.info-slot)도 인식
        Panel info = panel(sec(g, "info"), g.getInt("info-slot", 4), false, size, log, "gui.info",
                Material.PAPER, Material.PAPER);
        Panel anvil = panel(sec(g, "anvil"), 22, true, size, log, "gui.anvil",
                Material.ANVIL, Material.ANVIL);

        boolean targetClick = g.getBoolean("target-click-enhance", true);
        if (!targetClick && !(anvil.enabled() && anvil.clickEnhance()) && !(info.enabled() && info.clickEnhance())) {
            log.warning("[force.yml] 강화 버튼이 하나도 켜져 있지 않아 gui.target-click-enhance 를 true 로 처리합니다.");
            targetClick = true;
        }

        ConfigurationSection dz = sec(g, "design");
        Design design = new Design(dz.getBoolean("enable", dz.getBoolean("enabled", false)),
                dz.getString("name", "classic").trim(), dz.getBoolean("show-title", true),
                dz.getInt("x-offset", 0), dz.getBoolean("only-with-pack", false));

        Gui gui = new Gui(g.getString("title", "장비 강화"), rows, g.getBoolean("open-on-anvil", true),
                g.getString("permission", "").trim(), Math.max(0, g.getInt("click-cooldown-ticks", 4)),
                target, targetClick, filler, decos,
                parseItem(g.getConfigurationSection("target-empty"), Material.LIGHT_GRAY_STAINED_GLASS_PANE, log, false),
                targetInfo, info, anvil, design);

        // preview
        ConfigurationSection pv = sec(cfg, "preview");
        ConfigurationSection pc = sec(pv, "chances");
        ConfigurationSection ps = sec(pv, "stats");
        ConfigurationSection pk = sec(pv, "skills");
        PreviewCfg preview = new PreviewCfg(
                pc.getBoolean("hide-zero", true),
                pc.getString("success", "<green>성공: <success>%"),
                pc.getString("fail", "<gray>실패(유지): <fail>%"),
                pc.getString("down", "<gold>하락: <down>%"),
                pc.getString("destroy", "<red>파괴: <destroy>%"),
                pc.getString("down-guaranteed", "<gold>※ 실패하면 단계가 하락합니다"),
                pc.getString("destroy-guaranteed", "<red>※ 실패하면 아이템이 파괴됩니다"),
                ps.getString("line", "<namecolor><name></namecolor> <valuecolor><cur><unit></valuecolor> <dark_gray>→ <valuecolor><next><unit></valuecolor>"),
                ps.getBoolean("show-unchanged", false),
                pk.getBoolean("enabled", true),
                pk.getString("line", "<namecolor><name></namecolor> <gray>(해금)"),
                pk.getString("active-line", "<namecolor><name></namecolor>"),
                pk.getBoolean("show-active", false),
                pk.getBoolean("show-description", false));

        // legendary
        ConfigurationSection lg = sec(cfg, "legendary");
        ConfigurationSection lb = sec(lg, "broadcast");
        ConfigurationSection lr = sec(lg, "rename");
        Legendary legendary = new Legendary(
                lb.getBoolean("enabled", true), lb.getString("text", "<gold>전설의 <item>이(가) 탄생했습니다."),
                parseSound(lb.getConfigurationSection("sound"), log, "legendary"),
                lg.getBoolean("lightning", false),
                lr.getBoolean("enabled", false), lr.getString("text", "<player>의 <item>"));

        // restrictions
        ConfigurationSection ws = sec(sec(cfg, "restrictions"), "worlds");
        Set<String> wl = new HashSet<>();
        for (String w : ws.getStringList("list")) wl.add(w.toLowerCase(Locale.ROOT));
        Worlds worlds = new Worlds(ws.getString("mode", "all").toLowerCase(Locale.ROOT), wl);

        // lore
        ConfigurationSection lc = sec(cfg, "lore");
        ConfigurationSection ls = sec(lc, "stats");
        ConfigurationSection lk = sec(lc, "skills");
        List<String> layout = lc.isList("layout") ? lc.getStringList("layout") : List.of("level", "stats", "skills");
        boolean loreTop = lc.contains("position") ? !"bottom".equalsIgnoreCase(lc.getString("position")) : display.top();
        ConfigurationSection mc = sec(ls, "minecraft");
        VanillaCfg vanilla = new VanillaCfg("minecraft".equalsIgnoreCase(ls.getString("mode", "custom")),
                mc.getBoolean("include-enchantments", true), mc.getBoolean("hide-vanilla-tooltip", true),
                mc.getBoolean("extra-lines", true), mc.getBoolean("blank-line", true),
                mc.getString("header-color", "gray"), mc.getString("base-color", "dark_green"),
                mc.getString("plus-color", "blue"), mc.getString("minus-color", "red"));
        LoreCfg lore = new LoreCfg(lc.getBoolean("enabled", true), loreTop,
                lc.getBoolean("refresh-on-gui-open", true), lc.getBoolean("refresh-on-join", false),
                layout, lc.getString("separator", ""),
                new LoreCfg.Stats(ls.getBoolean("enabled", true), ls.getString("header", ""),
                        ls.getString("line", "<namecolor><name></namecolor> <valuecolor><value><unit></valuecolor>"),
                        ls.getString("locked-line", "<dark_gray><name>"),
                        ls.getBoolean("show-locked", false), ls.getBoolean("show-zero", false),
                        ls.getStringList("order"),
                        ls.getString("name-color", "gray"), ls.getString("value-color", "green"), vanilla),
                new LoreCfg.Skills(lk.getBoolean("enabled", true), lk.getString("header", ""),
                        lk.getString("line", "<namecolor><name></namecolor>"),
                        lk.getString("locked-line", "<dark_gray><name>"),
                        lk.getBoolean("show-locked", false), lk.getBoolean("show-description", false),
                        lk.getBoolean("locked-show-description", false),
                        lk.getString("description-line", "<dark_gray>  <desc>"),
                        lk.getStringList("order"), lk.getString("color", "light_purple")));

        int tick = Math.max(1, sec(cfg, "stats").getInt("tick-interval", 1));

        // sounds
        Map<String, SoundCfg> sounds = new HashMap<>();
        ConfigurationSection ss = sec(cfg, "sounds");
        for (String key : ss.getKeys(false)) {
            SoundCfg s = parseSound(ss.getConfigurationSection(key), log, key);
            if (s != null) sounds.put(key, s);
        }

        // effects (particles)
        Map<String, ParticleCfg> effects = new HashMap<>();
        ConfigurationSection es = sec(cfg, "effects");
        for (String key : es.getKeys(false)) {
            ConfigurationSection e = es.getConfigurationSection(key);
            if (e == null) continue;
            String name = e.getString("particle", "").trim();
            if (name.isEmpty()) continue;
            effects.put(key, new ParticleCfg(name.toLowerCase(Locale.ROOT), Math.max(1, e.getInt("count", 10)),
                    e.getDouble("spread", 0.3), e.getDouble("speed", 0.0)));
        }

        // messages
        Map<String, Msg> messages = new HashMap<>();
        ConfigurationSection ms = sec(cfg, "messages");
        for (String key : ms.getKeys(false)) {
            if (ms.isString(key)) {
                messages.put(key, new Msg(nz(ms.getString(key)), null, null, null, null, 0));
                continue;
            }
            ConfigurationSection m = ms.getConfigurationSection(key);
            if (m == null) continue;
            messages.put(key, new Msg(nz(m.getString("chat")), nz(m.getString("actionbar")),
                    nz(m.getString("title")), nz(m.getString("subtitle")),
                    nz(m.getString("broadcast")), m.getInt("broadcast-min-level", 0)));
        }

        return new ForceConfig(max, global, List.copyOf(rules), display, gui, legendary, worlds, lore, preview,
                tick, sounds, effects, messages);
    }

    // ------------------------------------------------------------------ helpers
    private static ConfigurationSection sec(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }

    private static String nz(String s) { return s == null || s.isBlank() ? null : s; }

    private static Pattern glob(String s) {
        String regex = Arrays.stream(s.trim().toUpperCase(Locale.ROOT).split("\\*", -1))
                .map(Pattern::quote).collect(Collectors.joining(".*"));
        return Pattern.compile(regex);
    }

    private static int slot(int v, int size, int fallback, Logger log, String path) {
        if (v >= 0 && v < size) return v;
        log.warning("[force.yml] " + path + " 값(" + v + ")이 GUI 크기를 벗어났습니다. " + fallback + " 사용");
        return Math.min(fallback, size - 1);
    }

    private static Panel panel(ConfigurationSection s, int defSlot, boolean defClick, int size, Logger log, String path, Material emptyDef, Material readyDef) {
        boolean enabled = s.getBoolean("enabled", false);
        int raw = s.getInt("slot", defSlot);
        int idx = enabled ? slot(raw, size, Math.min(defSlot, size - 1), log, path + ".slot") : Math.clamp(raw, 0, size - 1);
        return new Panel(enabled, idx, s.getBoolean("click-enhance", defClick),
                parseItem(s.getConfigurationSection("empty"), emptyDef, log, false),
                parseItem(s.getConfigurationSection("ready"), readyDef, log, false),
                parseItem(s.getConfigurationSection("max"), Material.NETHER_STAR, log, false));
    }

    /** hideDefault: 설정에 hide-tooltip 이 없을 때의 기본값 (필러/장식은 true, 나머지는 false) */
    private static GuiItem parseItem(ConfigurationSection s, Material def, Logger log, boolean hideDefault) {
        if (s == null) return null;
        String name = s.getString("material", def.name());
        Material m = Material.matchMaterial(name);
        if (m == null || m.isAir() || !m.isItem()) {
            log.warning("[force.yml] 알 수 없는 material: " + name + " (" + def + " 사용)");
            m = def;
        }
        return new GuiItem(m, s.getString("name"), s.getStringList("lore"), s.getBoolean("hide-tooltip", hideDefault));
    }

    private static SoundCfg parseSound(ConfigurationSection s, Logger log, String id) {
        if (s == null) return null;
        String name = s.getString("sound", "").trim();
        if (name.isEmpty() || name.equalsIgnoreCase("none")) return null;
        try {
            return new SoundCfg(Key.key(name.toLowerCase(Locale.ROOT)),
                    (float) s.getDouble("volume", 1.0), (float) s.getDouble("pitch", 1.0));
        } catch (RuntimeException e) {
            log.warning("[force.yml] sounds." + id + " 의 사운드 이름이 올바르지 않습니다: " + name);
            return null;
        }
    }

    private static boolean isOnFail(String mode) {
        String m = mode == null ? "" : mode.trim().toLowerCase(Locale.ROOT);
        return m.equals("on-fail") || m.equals("onfail") || m.equals("conditional");
    }

    /**
     * 단계별 확률 파싱.
     *  onFail = false (absolute) : success/down/destroy 가 전체 시도 중 절대 확률, 나머지는 실패(유지)
     *  onFail = true  (on-fail)  : success 는 절대 확률, down/destroy 는 "실패했을 때"의 조건부 확률.
     *                              실패 중 destroy% 가 파괴, 남은 실패 중 down% 가 하락, 나머지는 실패(유지)
     */
    private static ChanceTable parseChances(ConfigurationSection s, Logger log, String where, boolean onFail) {
        ChanceTable t = new ChanceTable();
        if (s == null) return t;
        for (String key : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(key);
            if (c == null) continue;
            int min, max;
            try {
                if (key.contains("-")) {
                    String[] sp = key.split("-");
                    min = Integer.parseInt(sp[0].trim());
                    max = Integer.parseInt(sp[1].trim());
                } else {
                    min = max = Integer.parseInt(key.trim());
                }
            } catch (RuntimeException e) {
                log.warning("[" + where + "] 단계 키를 읽을 수 없습니다: " + key);
                continue;
            }
            double downIn = c.getDouble("down", 0);
            double destroyIn = c.getDouble("destroy", 0);
            Chance chance;
            if (onFail) {
                double success = clamp(c.contains("success") ? c.getDouble("success") : 100);
                double downCond = clamp(downIn);
                double destroyCond = clamp(destroyIn);
                double fail = 100 - success;
                double destroyAbs = fail * destroyCond / 100.0;
                double downAbs = (fail - destroyAbs) * downCond / 100.0;
                chance = new Chance(success, downAbs, destroyAbs, downCond, destroyCond);
            } else {
                double success = c.contains("success") ? c.getDouble("success") : Math.max(0, 100 - downIn - destroyIn);
                if (success + downIn + destroyIn > 100.0001) {
                    log.warning("[" + where + "] '" + key + "' 확률 합계가 100%를 넘습니다. (성공 > 하락 > 파괴 순으로 적용)");
                }
                double fail = Math.max(0, 100 - success);
                double destroyOn = fail > 0 ? Math.min(100, destroyIn / fail * 100.0) : 0;
                double rest = fail - destroyIn;
                double downOn = rest > 0 ? Math.min(100, downIn / rest * 100.0) : 0;
                chance = new Chance(success, downIn, destroyIn, downOn, destroyOn);
            }
            t.ranges.add(new Range(min, max, chance));
        }
        return t;
    }

    private static double clamp(double v) { return Math.clamp(v, 0, 100); }
}
