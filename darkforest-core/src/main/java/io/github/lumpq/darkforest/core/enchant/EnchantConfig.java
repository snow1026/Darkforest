package io.github.lumpq.darkforest.core.enchant;

import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.common.Patterns;
import io.github.lumpq.darkforest.core.common.WorldFilter;
import io.github.lumpq.darkforest.core.common.gui.ConfigItem;
import io.github.lumpq.darkforest.core.common.math.Expr;
import io.github.lumpq.darkforest.core.enchant.engine.CountCurve;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** enchant.yml 을 읽은 결과 (불변). 설정을 다시 읽으면 새 객체로 교체됩니다. */
public final class EnchantConfig {
    private static final String FILE = "enchant.yml";

    public enum LevelMode { UNIFORM, LOW, HIGH, MAX, WEIGHTED }

    /** 인챈트 한 종류의 설정 */
    public record Rule(boolean enabled, double weight, int minLevel, int maxLevel) {}
    public record Count(int initial, int max, boolean fillImmediately, CountCurve curve) {}
    public record Levels(LevelMode mode, Map<Integer, Double> weights) {}
    public record Items(List<Pattern> include, List<Pattern> exclude) {
        public boolean matches(Material m) {
            return Patterns.any(include, m.name()) && !Patterns.any(exclude, m.name());
        }
    }
    public record Curses(boolean enabled, double defaultChance, Map<String, Double> chances, int maxPerRoll,
                         boolean countTowardCapacity, boolean permanent) {
        public boolean isCurse(String key) { return chances.containsKey(key) || key.endsWith("_curse"); }
        public double chance(String key) { return chances.getOrDefault(key, defaultChance); }
    }
    public record LockCfg(boolean enabled, int maxLocks, boolean blockGrindstone, boolean unlockEnabled) {}
    public record Display(String normal, String curse, String lockedMark, String permanentMark, boolean showMarks, boolean showSlotCount) {}
    public record ItemLore(boolean enabled, boolean top, List<String> lines, String lockLine, String permanentLine, boolean showLocks) {}

    public record Deco(List<Integer> slots, ConfigItem item) {}
    public record Panel(boolean enabled, int slot, boolean click, ConfigItem empty, ConfigItem ready, ConfigItem blocked) {}
    public record TargetInfo(boolean enabled, boolean top, String separator, List<String> lines, List<String> blockedLines) {}
    /** 리소스팩 배경. rows 는 이미지가 그려진 창 줄 수 */
    public record Design(boolean enable, String name, boolean showTitle, int rows) {
        public Design disabled() { return new Design(false, name, showTitle, rows); }
    }

    public record Gui(String title, int rows, boolean openOnTable, String permission, int clickCooldown,
                      int targetSlot, boolean targetClickRoll, ConfigItem filler, List<Deco> decorations,
                      ConfigItem targetEmpty, TargetInfo targetInfo, Panel roll, Panel settings, Design design) {
        public int size() { return rows * 9; }
    }

    public record Back(boolean enabled, int column, ConfigItem item) {}
    public record LockGui(String title, int itemColumn, int booksPerRow, int maxRows, int clickCooldown,
                          Design design, ConfigItem filler, Back back, TargetInfo itemInfo,
                          ConfigItem bookFree, ConfigItem bookLocked, ConfigItem bookUnlockable,
                          ConfigItem bookPermanent, ConfigItem bookLimit) {}

    private final Items items;
    private final Count count;
    private final Rule defaultRule;
    private final Map<String, Rule> rules;
    private final Levels levels;
    private final Curses curses;
    private final LockCfg lock;
    private final Display display;
    private final ItemLore itemLore;
    private final WorldFilter worlds;
    private final Gui gui;
    private final LockGui lockGui;
    private final Map<String, Feedback.SoundCfg> sounds;
    private final Map<String, Feedback.ParticleCfg> effects;
    private final Map<String, Feedback.Msg> messages;

    private EnchantConfig(Items items, Count count, Rule defaultRule, Map<String, Rule> rules, Levels levels,
                          Curses curses, LockCfg lock, Display display, ItemLore itemLore, WorldFilter worlds,
                          Gui gui, LockGui lockGui, Map<String, Feedback.SoundCfg> sounds,
                          Map<String, Feedback.ParticleCfg> effects, Map<String, Feedback.Msg> messages) {
        this.items = items;
        this.count = count;
        this.defaultRule = defaultRule;
        this.rules = rules;
        this.levels = levels;
        this.curses = curses;
        this.lock = lock;
        this.display = display;
        this.itemLore = itemLore;
        this.worlds = worlds;
        this.gui = gui;
        this.lockGui = lockGui;
        this.sounds = sounds;
        this.effects = effects;
        this.messages = messages;
    }

    public Items items() { return items; }
    public Count count() { return count; }
    public Levels levels() { return levels; }
    public Curses curses() { return curses; }
    public LockCfg lock() { return lock; }
    public Display display() { return display; }
    public ItemLore itemLore() { return itemLore; }
    public WorldFilter restrictions() { return worlds; }
    public Gui gui() { return gui; }
    public LockGui lockGui() { return lockGui; }
    public Map<String, Feedback.SoundCfg> sounds() { return sounds; }
    public Map<String, Feedback.ParticleCfg> effects() { return effects; }
    public Map<String, Feedback.Msg> messages() { return messages; }

    /** 인챈트 id("minecraft:sharpness") 별 설정 (없으면 default) */
    public Rule rule(String key) { return rules.getOrDefault(key, defaultRule); }

    /** "sharpness" -> "minecraft:sharpness" (소문자) */
    public static String normalizeKey(String key) {
        String k = key.trim().toLowerCase(Locale.ROOT);
        return k.contains(":") ? k : "minecraft:" + k;
    }

    // ------------------------------------------------------------------ load
    public static EnchantConfig load(Logger log, FileConfiguration cfg) {
        // items
        ConfigurationSection is = sec(cfg, "items");
        List<String> inc = is.isList("include") ? is.getStringList("include") : List.of("*");
        Items items = new Items(inc.stream().map(Patterns::glob).toList(), is.getStringList("exclude").stream().map(Patterns::glob).toList());

        // count
        ConfigurationSection cs = sec(cfg, "count");
        int max = Math.max(1, cs.getInt("max", 5));
        int initial = Math.clamp(cs.getInt("initial", 1), 1, max);
        Count count = new Count(initial, max, cs.getBoolean("fill-new-slot-immediately", false), curve(sec(cs, "growth"), log));

        // enchants
        ConfigurationSection es = sec(cfg, "enchants");
        Rule def = rule(sec(es, "default"), new Rule(true, 10, 1, 0));
        Map<String, Rule> rules = new HashMap<>();
        ConfigurationSection list = sec(es, "list");
        for (String k : list.getKeys(false)) {
            ConfigurationSection r = list.getConfigurationSection(k);
            if (r != null) rules.put(normalizeKey(k), rule(r, def));
        }
        ConfigurationSection ls = sec(es, "levels");
        LevelMode mode;
        try {
            mode = LevelMode.valueOf(ls.getString("mode", "uniform").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("[enchant.yml] enchants.levels.mode 를 알 수 없습니다. uniform 사용");
            mode = LevelMode.UNIFORM;
        }
        Map<Integer, Double> weights = new HashMap<>();
        ConfigurationSection ws = sec(ls, "weights");
        for (String k : ws.getKeys(false)) {
            try {
                weights.put(Integer.parseInt(k.trim()), ws.getDouble(k));
            } catch (NumberFormatException ignored) { }
        }
        Levels levels = new Levels(mode, weights);

        // curses
        ConfigurationSection cu = sec(cfg, "curses");
        Map<String, Double> chances = new HashMap<>();
        ConfigurationSection cl = sec(cu, "list");
        double defChance = Math.clamp(cu.getDouble("default-chance", 0.1), 0.0, 100.0);
        for (String k : cl.getKeys(false)) {
            ConfigurationSection c = cl.getConfigurationSection(k);
            double v = c != null ? c.getDouble("chance", defChance) : cl.getDouble(k, defChance);
            chances.put(normalizeKey(k), Math.clamp(v, 0.0, 100.0));
        }
        Curses curses = new Curses(cu.getBoolean("enabled", true), defChance, Map.copyOf(chances),
                Math.max(0, cu.getInt("max-per-roll", 0)), cu.getBoolean("count-toward-capacity", false),
                cu.getBoolean("permanent-lock", true));

        // lock
        ConfigurationSection lk = sec(cfg, "lock");
        LockCfg lock = new LockCfg(lk.getBoolean("enabled", true), Math.max(0, lk.getInt("max-locks", 0)),
                lk.getBoolean("block-grindstone", true), sec(cfg, "unlock").getBoolean("enabled", false));

        // display / lore
        ConfigurationSection ds = sec(cfg, "display");
        Display display = new Display(ds.getString("normal", "<gray><enchant> <level>"),
                ds.getString("curse", "<red><enchant>"), ds.getString("locked-mark", "<gold>[고정]"),
                ds.getString("permanent-mark", "<dark_red>[영구]"),
                ds.getBoolean("show-lock-marks", false), ds.getBoolean("show-slot-count", false));
        ConfigurationSection il = sec(cfg, "item-lore");
        ItemLore itemLore = new ItemLore(il.getBoolean("enabled", true),
                !"bottom".equalsIgnoreCase(il.getString("position", "bottom")),
                il.isList("lines") ? il.getStringList("lines") : List.of("<gray>인챈트 슬롯: <white><enchants></white>/<capacity>", "<lock-list>"),
                il.getString("lock-line", "<gold>[고정] <enchant> <level>"),
                il.getString("permanent-line", "<dark_red>[영구 고정] <enchant>"), il.getBoolean("show-locks", false));

        WorldFilter worlds = WorldFilter.parse(sec(sec(cfg, "restrictions"), "worlds"));

        return new EnchantConfig(items, count, def, Map.copyOf(rules), levels, curses, lock, display, itemLore, worlds,
                gui(sec(cfg, "gui"), log), lockGui(sec(cfg, "lock-gui"), log),
                Feedback.parseSounds(sec(cfg, "sounds"), log, FILE),
                Feedback.parseEffects(sec(cfg, "effects")),
                Feedback.parseMessages(sec(cfg, "messages")));
    }

    // ------------------------------------------------------------------ helpers
    private static Rule rule(ConfigurationSection s, Rule base) {
        return new Rule(s.getBoolean("enabled", base.enabled()), s.getDouble("weight", base.weight()),
                Math.max(1, s.getInt("min-level", base.minLevel())), Math.max(0, s.getInt("max-level", base.maxLevel())));
    }

    private static CountCurve curve(ConfigurationSection g, Logger log) {
        CountCurve.Mode mode;
        try {
            mode = CountCurve.Mode.valueOf(g.getString("mode", "formula").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("[enchant.yml] count.growth.mode 를 알 수 없습니다. formula 사용");
            mode = CountCurve.Mode.FORMULA;
        }
        String formula = g.getString("formula", "100 / pow(2, x)");
        String err = Expr.validate(formula, Set.of("x", "capacity", "max", "rolls", "locks", "enchants"));
        if (err != null) log.warning("[enchant.yml] count.growth.formula 오류 (" + formula + "): " + err);
        NavigableMap<Integer, Double> table = new TreeMap<>();
        ConfigurationSection ts = sec(g, "table");
        for (String k : ts.getKeys(false)) {
            try {
                table.put(Integer.parseInt(k.trim()), ts.getDouble(k));
            } catch (NumberFormatException ignored) { }
        }
        return new CountCurve(mode, formula, table, g.getDouble("constant", 20), g.getDouble("default", 0),
                g.getDouble("min", 0), g.getDouble("max", 100));
    }

    private static Design design(ConfigurationSection dz, String defName) {
        return new Design(dz.getBoolean("enable", true), dz.getString("name", defName).trim(),
                dz.getBoolean("show-title", true), dz.getInt("rows", 5));
    }

    private static ConfigItem item(ConfigurationSection s, Material def, Logger log, boolean hide) {
        return ConfigItem.parse(s, def, log, hide, FILE);
    }

    private static TargetInfo info(ConfigurationSection ti, List<String> defLines) {
        return new TargetInfo(ti.getBoolean("enabled", true), "top".equalsIgnoreCase(ti.getString("position", "bottom")),
                ti.getString("separator", " "), ti.isList("lines") ? ti.getStringList("lines") : defLines,
                ti.isList("blocked-lines") ? ti.getStringList("blocked-lines") : List.of());
    }

    private static Panel panel(ConfigurationSection s, int defSlot, int size, boolean defClick, Material mat, Logger log) {
        boolean enabled = s.getBoolean("enabled", false);
        int slot = s.getInt("slot", defSlot);
        if (slot < 0 || slot >= size) {
            if (enabled) log.warning("[enchant.yml] 슬롯 " + slot + " 이(가) GUI 크기를 벗어났습니다. " + Math.min(defSlot, size - 1) + " 사용");
            slot = Math.min(defSlot, size - 1);
        }
        return new Panel(enabled, slot, s.getBoolean("click-roll", defClick),
                item(s.getConfigurationSection("empty"), mat, log, false),
                item(s.getConfigurationSection("ready"), mat, log, false),
                item(s.getConfigurationSection("blocked"), Material.BARRIER, log, false));
    }

    private static Gui gui(ConfigurationSection g, Logger log) {
        int rows = Math.clamp(g.getInt("rows", 4), 1, 6);
        int size = rows * 9;
        int target = g.getInt("target-slot", 13);
        if (target < 0 || target >= size) {
            log.warning("[enchant.yml] gui.target-slot 값(" + target + ")이 GUI 크기를 벗어났습니다. " + Math.min(13, size - 1) + " 사용");
            target = Math.min(13, size - 1);
        }
        ConfigurationSection f = g.getConfigurationSection("filler");
        ConfigItem filler = (f != null && f.getBoolean("enabled", true)) ? item(f, Material.GRAY_STAINED_GLASS_PANE, log, true) : null;
        List<Deco> decos = new ArrayList<>();
        ConfigurationSection ds = sec(g, "decorations");
        for (String key : ds.getKeys(false)) {
            ConfigurationSection s = ds.getConfigurationSection(key);
            if (s == null) continue;
            decos.add(new Deco(s.getIntegerList("slots").stream().filter(i -> i >= 0 && i < size).toList(),
                    item(s, Material.BLACK_STAINED_GLASS_PANE, log, true)));
        }
        Panel roll = panel(sec(g, "roll-button"), 31, size, true, Material.ENCHANTING_TABLE, log);
        Panel settings = panel(sec(g, "settings-button"), 22, size, false, Material.COMPARATOR, log);
        boolean click = g.getBoolean("target-click-roll", true);
        if (!click && !(roll.enabled() && roll.click())) {
            log.warning("[enchant.yml] 굴리기 버튼이 하나도 켜져 있지 않아 gui.target-click-roll 을 true 로 처리합니다.");
            click = true;
        }
        return new Gui(g.getString("title", "랜덤 인챈트"), rows, g.getBoolean("open-on-table", true),
                g.getString("permission", "").trim(), Math.max(0, g.getInt("click-cooldown-ticks", 4)), target, click,
                filler, decos, item(g.getConfigurationSection("target-empty"), Material.LIGHT_GRAY_STAINED_GLASS_PANE, log, false),
                info(sec(g, "target-info"), List.of("<enchants>", "<costs>")), roll, settings, design(sec(g, "design"), "gui/enchant"));
    }

    private static LockGui lockGui(ConfigurationSection g, Logger log) {
        ConfigurationSection f = g.getConfigurationSection("filler");
        ConfigItem filler = (f != null && f.getBoolean("enabled", true)) ? item(f, Material.GRAY_STAINED_GLASS_PANE, log, true) : null;
        ConfigurationSection b = sec(g, "back-button");
        ConfigurationSection bk = sec(g, "book");
        return new LockGui(g.getString("title", "인챈트 고정"), Math.clamp(g.getInt("item-column", 4), 0, 8),
                Math.clamp(g.getInt("books-per-row", 9), 1, 9), Math.clamp(g.getInt("max-rows", 6), 2, 6),
                Math.max(0, g.getInt("click-cooldown-ticks", 4)), design(sec(g, "design"), "gui/lock"), filler,
                new Back(b.getBoolean("enabled", true), Math.clamp(b.getInt("column", 0), 0, 8), item(b, Material.ARROW, log, false)),
                info(sec(g, "item-info"), List.of()),
                item(bk.getConfigurationSection("free"), Material.ENCHANTED_BOOK, log, false),
                item(bk.getConfigurationSection("locked"), Material.ENCHANTED_BOOK, log, false),
                item(bk.getConfigurationSection("unlockable"), Material.ENCHANTED_BOOK, log, false),
                item(bk.getConfigurationSection("permanent"), Material.ENCHANTED_BOOK, log, false),
                item(bk.getConfigurationSection("limit"), Material.ENCHANTED_BOOK, log, false));
    }

    private static ConfigurationSection sec(ConfigurationSection parent, String path) {
        ConfigurationSection s = parent.getConfigurationSection(path);
        return s != null ? s : new MemoryConfiguration();
    }
}
