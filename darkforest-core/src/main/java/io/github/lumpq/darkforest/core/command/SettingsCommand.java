package io.github.lumpq.darkforest.core.command;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.config.Configs;
import io.github.lumpq.darkforest.core.game.nether.Schedule;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.darkforest.core.util.Keys;
import io.github.lumpq.snowlib.Snow;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * /df <item|enhance|enchant|end|pylon|game> settings <경로...> [값]
 * 값을 생략하면 현재 값을 보여주고, 값을 주면 yml 파일에 저장한 뒤 바로 다시 읽습니다.
 * 새 설정을 열어주려면 settings() 에 한 줄만 추가하면 됩니다.
 */
public final class SettingsCommand {
    private static final String CONFIG = "config.yml";
    private static final String ENHANCE = "enhance.yml";
    private static final String ITEMS = "items.yml";
    private static final String ENCHANT = "enchant.yml";
    private static final String END = "world.yml";
    private static final int MAX_SUGGESTIONS = 2000;

    private static final Map<String, List<String>> CHOICES = Map.of(
            "pylon.upgrade.mode", List.of("tree", "level"),
            "pylon.upgrade.scope", List.of("family", "pylon"),
            "pylon.redeem.method", List.of("vote", "random"),
            "family.vote.tie", List.of("leader", "fail"),
            "pylon.place.height-rule", List.of("at-or-below", "exact", "at-or-above"),
            "game.chat.mode", List.of("blocked", "family", "all"),
            "materials.dismantle.grindstone", List.of("menu", "blocked", "vanilla"),
            "pylon.break.drop", List.of("own", "always", "never"),
            "pylon.recruit.algorithm.sessions", List.of("latest", "all"));

    private enum Kind { BOOL, INT, DOUBLE, CHOICE, TEXT, MATERIAL, SOUND, PARTICLE, ENTITY, DURATION, TIME, DATETIME, ZONE, WORLDS }

    private record Setting(String path, String file, String key, Kind kind, double min, double max, List<String> choices) {}

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;

    public SettingsCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    // ------------------------------------------------------------ 설정 목록
    private List<Setting> settings(String category) {
        List<Setting> l = new ArrayList<>();
        switch (category) {
            case "enhance" -> enhance(l);
            case "enchant" -> enchant(l);
            case "end" -> end(l);
            case "item" -> {
                auto(l, "world.yml", "item-rules");
                auto(l, "items.yml", "materials");
            }
            case "pylon" -> auto(l, "pylon.yml", "pylon");
            case "game" -> {
                auto(l, "team.yml", "game");
                auto(l, "team.yml", "family");
            }
            default -> { }
        }
        return l;
    }

    /** 기본 파일에 있는 값을 모두 열어 줌. 목록과 메시지는 파일에서 직접 수정 */
    private void auto(List<Setting> l, String file, String root) {
        var defaults = darkforest.configs().load(file).getDefaults();
        var section = defaults == null ? null : defaults.getConfigurationSection(root);
        if (section == null) return;
        for (String key : section.getKeys(true)) {
            if (key.startsWith("messages") || key.contains(".commands.")) continue;
            Object value = section.get(key);
            String path = root.equals("family") ? "family." + key : key;
            List<String> choices = CHOICES.get(root + "." + key);
            Kind kind = choices != null ? Kind.CHOICE : value instanceof Boolean ? Kind.BOOL : value instanceof Integer ? Kind.INT : value instanceof Number ? Kind.DOUBLE
                    : !(value instanceof String) ? null : key.endsWith("material") ? Kind.MATERIAL : key.endsWith("-sound") ? Kind.SOUND : Kind.TEXT;
            if (kind != null) l.add(new Setting(path, file, root + "." + key, kind, -1, 1_000_000, choices == null ? List.of() : choices));
        }
    }

    private static void common(List<Setting> l) {
        add(l, "effects-enabled", CONFIG, "feedback.effects.enabled", Kind.BOOL);
        l.add(new Setting("effects-origin", CONFIG, "feedback.effects.origin", Kind.CHOICE, 0, 0, List.of("player", "block")));
    }

    private void enhance(List<Setting> l) {
        common(l);
        add(l, "enabled", CONFIG, "enhance.enabled", Kind.BOOL);
        add(l, "debug", CONFIG, "debug", Kind.BOOL);
        same(l, CONFIG, "logging.enhance-results", Kind.BOOL);
        for (String id : List.of("attack-speed", "damage-boost", "mining-efficiency", "projectile-count", "max-health", "armor", "move-speed")) {
            same(l, CONFIG, "registry.stats." + id, Kind.BOOL);
        }
        for (String id : List.of("invulnerability-ignore", "shield-delete", "shield-break", "armor-ignore", "stun",
                "double-drop", "auto-pickup", "thunder-strike", "damage-immunity", "damage-reduction", "thorns",
                "double-jump", "unbreakable", "life-steal")) {
            same(l, CONFIG, "registry.skills." + id, Kind.BOOL);
        }

        num(l, ENHANCE, "max-level", Kind.INT, 1, 100);
        choice(l, ENHANCE, "chance-mode", "on-fail", "absolute");
        int max = darkforest.enhanceEngine().config().maxLevel();
        for (int i = 1; i <= max; i++) {
            for (String part : List.of("success", "down", "destroy")) {
                num(l, ENHANCE, "chances." + i + "." + part, Kind.DOUBLE, 0, 100);
            }
        }
        choice(l, ENHANCE, "restrictions.worlds.mode", "all", "whitelist", "blacklist");
        same(l, ENHANCE, "restrictions.worlds.list", Kind.WORLDS);

        same(l, ENHANCE, "legendary.broadcast.enabled", Kind.BOOL);
        sound(l);
        same(l, ENHANCE, "legendary.lightning", Kind.BOOL);
        same(l, ENHANCE, "legendary.rename.enabled", Kind.BOOL);

        for (String k : List.of("success", "fail", "down", "destroy", "protect", "legendary")) {
            same(l, ENHANCE, "effects." + k + ".particle", Kind.PARTICLE);
            num(l, ENHANCE, "effects." + k + ".count", Kind.INT, 1, 1000);
            num(l, ENHANCE, "effects." + k + ".spread", Kind.DOUBLE, 0, 16);
            num(l, ENHANCE, "effects." + k + ".speed", Kind.DOUBLE, 0, 10);
        }
        for (String k : List.of("select", "invalid", "success", "fail", "down", "destroy", "max", "no-cost", "protect")) {
            sound(l, ENHANCE, "sounds." + k);
        }

        choice(l, ENHANCE, "display.mode", "star", "number");
        choice(l, ENHANCE, "display.position", "top", "bottom");
        same(l, ENHANCE, "display.star.show-empty", Kind.BOOL);
        same(l, ENHANCE, "lore.enabled", Kind.BOOL);
        choice(l, ENHANCE, "lore.position", "top", "bottom");
        same(l, ENHANCE, "lore.refresh-on-gui-open", Kind.BOOL);
        same(l, ENHANCE, "lore.refresh-on-join", Kind.BOOL);
        same(l, ENHANCE, "lore.stats.enabled", Kind.BOOL);
        choice(l, ENHANCE, "lore.stats.mode", "custom", "minecraft");
        same(l, ENHANCE, "lore.stats.show-locked", Kind.BOOL);
        same(l, ENHANCE, "lore.skills.enabled", Kind.BOOL);
        same(l, ENHANCE, "lore.skills.show-locked", Kind.BOOL);
        same(l, ENHANCE, "lore.skills.show-description", Kind.BOOL);
        same(l, ENHANCE, "preview.chances.hide-zero", Kind.BOOL);

        same(l, ENHANCE, "gui.open-on-anvil", Kind.BOOL);
        num(l, ENHANCE, "gui.click-cooldown-ticks", Kind.INT, 0, 200);
        same(l, ENHANCE, "gui.target-click-enhance", Kind.BOOL);
        same(l, ENHANCE, "gui.design.enable", Kind.BOOL);
        same(l, ENHANCE, "gui.filler.enabled", Kind.BOOL);
        same(l, ENHANCE, "gui.filler.material", Kind.MATERIAL);
        same(l, ENHANCE, "gui.target-empty.material", Kind.MATERIAL);
        for (String panel : List.of("info", "anvil")) {
            same(l, ENHANCE, "gui." + panel + ".enabled", Kind.BOOL);
            same(l, ENHANCE, "gui." + panel + ".click-enhance", Kind.BOOL);
            for (String state : List.of("empty", "ready", "max")) {
                same(l, ENHANCE, "gui." + panel + "." + state + ".material", Kind.MATERIAL);
            }
        }

        for (String k : List.of("success", "fail", "down", "destroy")) {
            mappedNum(l, "refund." + k, "enhance.refund." + k, 0, 100);
        }
    }

    private void enchant(List<Setting> l) {
        common(l);
        same(l, ENCHANT, "display.show-slot-count", Kind.BOOL);
        add(l, "enabled", CONFIG, "enchant.enabled", Kind.BOOL);
        add(l, "debug", CONFIG, "debug", Kind.BOOL);
        for (String id : List.of("item", "exp-level", "exp-points", "food", "health", "money")) {
            add(l, "cost-type." + id, CONFIG, "registry.costs." + id, Kind.BOOL);
        }

        // 인챈트 슬롯(개수)
        num(l, ENCHANT, "count.initial", Kind.INT, 1, 100);
        num(l, ENCHANT, "count.max", Kind.INT, 1, 100);
        same(l, ENCHANT, "count.fill-new-slot-immediately", Kind.BOOL);
        choice(l, ENCHANT, "count.growth.mode", "formula", "table", "constant");
        same(l, ENCHANT, "count.growth.formula", Kind.TEXT);
        num(l, ENCHANT, "count.growth.constant", Kind.DOUBLE, 0, 100);
        num(l, ENCHANT, "count.growth.default", Kind.DOUBLE, 0, 100);
        num(l, ENCHANT, "count.growth.min", Kind.DOUBLE, 0, 100);
        num(l, ENCHANT, "count.growth.max", Kind.DOUBLE, 0, 100);
        for (int x = 1; x <= 10; x++) num(l, ENCHANT, "count.growth.table." + x, Kind.DOUBLE, 0, 100);

        // 일반 인챈트 기본값 / 레벨 방식
        same(l, ENCHANT, "enchants.default.enabled", Kind.BOOL);
        num(l, ENCHANT, "enchants.default.weight", Kind.DOUBLE, 0, 100000);
        num(l, ENCHANT, "enchants.default.min-level", Kind.INT, 1, 255);
        num(l, ENCHANT, "enchants.default.max-level", Kind.INT, 0, 255);
        choice(l, ENCHANT, "enchants.levels.mode", "uniform", "low", "high", "max", "weighted");

        // 저주
        same(l, ENCHANT, "curses.enabled", Kind.BOOL);
        num(l, ENCHANT, "curses.default-chance", Kind.DOUBLE, 0, 100);
        num(l, ENCHANT, "curses.max-per-roll", Kind.INT, 0, 50);
        same(l, ENCHANT, "curses.count-toward-capacity", Kind.BOOL);
        same(l, ENCHANT, "curses.permanent-lock", Kind.BOOL);
        for (String key : new java.util.TreeSet<>(darkforest.enchantEngine().config().curses().chances().keySet())) {
            String shortKey = key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
            num(l, ENCHANT, "curses.list." + shortKey + ".chance", Kind.DOUBLE, 0, 100);
        }

        // items.yml 의 인챈트 비용 증가 규칙
        for (String sec : List.of("roll", "lock", "unlock")) {
            mappedChoice(l, sec + ".scaling.mode", "enchant." + sec + ".scaling.mode", "none", "add", "multiply", "power", "table", "formula");
            mappedChoice(l, sec + ".scaling.variable", "enchant." + sec + ".scaling.variable", "locks", "rolls", "enchants", "capacity", "max", "level", "cursed", "count");
            mappedNum(l, sec + ".scaling.step", "enchant." + sec + ".scaling.step", -1000000, 1000000);
            mappedNum(l, sec + ".scaling.factor", "enchant." + sec + ".scaling.factor", 0, 1000);
            mappedNum(l, sec + ".scaling.exponent", "enchant." + sec + ".scaling.exponent", 0, 20);
            add(l, sec + ".scaling.formula", ITEMS, "costs.enchant." + sec + ".scaling.formula", Kind.TEXT);
            mappedChoice(l, sec + ".scaling.round", "enchant." + sec + ".scaling.round", "ceil", "floor", "round", "none");
            mappedNum(l, sec + ".scaling.min", "enchant." + sec + ".scaling.min", 0, 1000000000);
            mappedNum(l, sec + ".scaling.max", "enchant." + sec + ".scaling.max", 0, 1000000000);
        }

        // 고정
        same(l, ENCHANT, "lock.enabled", Kind.BOOL);
        num(l, ENCHANT, "lock.max-locks", Kind.INT, 0, 100);
        same(l, ENCHANT, "lock.block-grindstone", Kind.BOOL);
        same(l, ENCHANT, "unlock.enabled", Kind.BOOL);

        // 창 / 표시
        same(l, ENCHANT, "gui.open-on-table", Kind.BOOL);
        num(l, ENCHANT, "gui.rows", Kind.INT, 1, 6);
        num(l, ENCHANT, "gui.click-cooldown-ticks", Kind.INT, 0, 200);
        same(l, ENCHANT, "gui.target-click-roll", Kind.BOOL);
        same(l, ENCHANT, "gui.design.enable", Kind.BOOL);
        same(l, ENCHANT, "gui.filler.enabled", Kind.BOOL);
        same(l, ENCHANT, "gui.filler.material", Kind.MATERIAL);
        same(l, ENCHANT, "gui.roll-button.enabled", Kind.BOOL);
        same(l, ENCHANT, "gui.settings-button.enabled", Kind.BOOL);
        num(l, ENCHANT, "lock-gui.books-per-row", Kind.INT, 1, 9);
        same(l, ENCHANT, "lock-gui.back-button.enabled", Kind.BOOL);
        same(l, ENCHANT, "lock-gui.design.enable", Kind.BOOL);
        same(l, ENCHANT, "item-lore.enabled", Kind.BOOL);
        choice(l, ENCHANT, "item-lore.position", "top", "bottom");
        choice(l, ENCHANT, "restrictions.worlds.mode", "all", "whitelist", "blacklist");
        same(l, ENCHANT, "restrictions.worlds.list", Kind.WORLDS);

        for (String k : List.of("select", "invalid", "roll", "grow", "curse", "lock", "unlock", "no-cost")) {
            sound(l, ENCHANT, "sounds." + k);
        }
        for (String k : List.of("roll", "grow", "curse", "lock")) {
            same(l, ENCHANT, "effects." + k + ".particle", Kind.PARTICLE);
            num(l, ENCHANT, "effects." + k + ".count", Kind.INT, 1, 1000);
            num(l, ENCHANT, "effects." + k + ".spread", Kind.DOUBLE, 0, 16);
            num(l, ENCHANT, "effects." + k + ".speed", Kind.DOUBLE, 0, 10);
        }
    }

    private static void end(List<Setting> l) {
        same(l, END, "end-access.enabled", Kind.BOOL);
        same(l, END, "end-access.timezone", Kind.ZONE);
        same(l, END, "end-access.kick-players-on-close", Kind.BOOL);

        // schedules 는 목록이라 "schedule.<종류>.<항목>" 으로 다룹니다.
        for (String type : List.of("fixed", "daily", "weekly", "monthly")) {
            schedule(l, type, "enabled", Kind.BOOL);
            if (type.equals("fixed")) {
                schedule(l, type, "start", Kind.DATETIME);
                schedule(l, type, "end", Kind.DATETIME);
                continue;
            }
            schedule(l, type, "time", Kind.TIME);
            schedule(l, type, "duration", Kind.DURATION);
        }
        l.add(new Setting("schedule.weekly.day-of-week", END, "schedule:weekly:day-of-week", Kind.CHOICE, 0, 0,
                List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY")));
        l.add(new Setting("schedule.monthly.day-of-month", END, "schedule:monthly:day-of-month", Kind.INT, 1, 31, List.of()));

        same(l, END, "end-fall.enabled", Kind.BOOL);
        num(l, END, "end-fall.height", Kind.DOUBLE, 0, 2000);
        same(l, END, "end-fall.cancel-fall-damage", Kind.BOOL);

        num(l, END, "dragon.health", Kind.DOUBLE, 0, 1024);
        num(l, END, "dragon.attack-damage", Kind.DOUBLE, -1, 1000);
        for (String key : List.of("enabled", "replace-experience")) same(l, END, "dragon.rewards." + key, Kind.BOOL);
        for (String key : List.of("value.min", "value.max", "radius")) num(l, END, "dragon.rewards." + key, Kind.DOUBLE, 0, 1_000_000_000);
        num(l, END, "dragon.rewards.max-items", Kind.INT, 0, 10_000);
        num(l, END, "dragon.rewards.piles", Kind.INT, 1, 200);
        same(l, END, "dragon.respawn.allowed", Kind.BOOL);
        num(l, END, "dragon.breath.count", Kind.INT, 1, 30);
        num(l, END, "dragon.breath.spread-degrees", Kind.DOUBLE, 0, 90);

        for (String s : List.of("lightning", "minions", "roar", "meteor")) {
            same(l, END, "dragon.skills." + s + ".enabled", Kind.BOOL);
            num(l, END, "dragon.skills." + s + ".interval-seconds", Kind.INT, 1, 3600);
        }
        num(l, END, "dragon.skills.lightning.targets", Kind.INT, 1, 50);
        same(l, END, "dragon.skills.minions.entity", Kind.ENTITY);
        num(l, END, "dragon.skills.minions.count", Kind.INT, 1, 50);
        num(l, END, "dragon.skills.minions.max-alive", Kind.INT, 1, 200);
        num(l, END, "dragon.skills.roar.radius", Kind.DOUBLE, 0, 200);
        num(l, END, "dragon.skills.roar.knockback", Kind.DOUBLE, 0, 10);
        num(l, END, "dragon.skills.roar.blindness-seconds", Kind.INT, 0, 60);
        num(l, END, "dragon.skills.meteor.targets", Kind.INT, 1, 50);
        num(l, END, "dragon.skills.meteor.fireballs-per-target", Kind.INT, 1, 20);
        num(l, END, "dragon.skills.meteor.spawn-height", Kind.DOUBLE, 1, 100);
        num(l, END, "dragon.skills.meteor.power", Kind.DOUBLE, 0, 10);

        same(l, END, "end-close.enabled", Kind.BOOL);
        same(l, END, "end-close.delay", Kind.DURATION);
        same(l, END, "end-close.reopen-on-respawn", Kind.BOOL);
        same(l, END, "end-city.allow-access", Kind.BOOL);
        num(l, END, "end-city.main-island-radius", Kind.DOUBLE, 100, 100000);

        same(l, END, "nether-fire.enabled", Kind.BOOL);
        num(l, END, "nether-fire.check-interval-ticks", Kind.INT, 1, 1200);
        num(l, END, "nether-fire.ignite-ticks", Kind.INT, 1, 1200);
        same(l, END, "nether-fire.skip-in-water", Kind.BOOL);

        same(l, END, "warden-drop.enabled", Kind.BOOL);
        num(l, END, "warden-drop.chance", Kind.DOUBLE, 0, 1);
        num(l, END, "warden-drop.amount", Kind.INT, 1, 64);
        choice(l, END, "warden-drop.potion-type", "POTION", "SPLASH_POTION", "LINGERING_POTION");
        same(l, END, "warden-drop.duration", Kind.DURATION);
    }

    private static void add(List<Setting> l, String path, String file, String key, Kind kind) {
        l.add(new Setting(path, file, key, kind, 0, 0, List.of()));
    }

    private static void same(List<Setting> l, String file, String key, Kind kind) {
        add(l, key, file, key, kind);
    }

    private static void num(List<Setting> l, String file, String key, Kind kind, double min, double max) {
        l.add(new Setting(key, file, key, kind, min, max, List.of()));
    }

    private static void mappedNum(List<Setting> l, String path, String key, double min, double max) {
        l.add(new Setting(path, ITEMS, "costs." + key, Kind.DOUBLE, min, max, List.of()));
    }

    private static void choice(List<Setting> l, String file, String key, String... choices) {
        l.add(new Setting(key, file, key, Kind.CHOICE, 0, 0, List.of(choices)));
    }

    private static void mappedChoice(List<Setting> l, String path, String key, String... choices) {
        l.add(new Setting(path, ITEMS, "costs." + key, Kind.CHOICE, 0, 0, List.of(choices)));
    }

    private static void sound(List<Setting> l) { sound(l, ENHANCE, "legendary.broadcast.sound"); }

    private static void sound(List<Setting> l, String file, String base) {
        same(l, file, base + ".sound", Kind.SOUND);
        num(l, file, base + ".volume", Kind.DOUBLE, 0, 10);
        num(l, file, base + ".pitch", Kind.DOUBLE, 0.5, 2);
    }

    private static void schedule(List<Setting> l, String type, String field, Kind kind) {
        add(l, "schedule." + type + "." + field, END, "schedule:" + type + ":" + field, kind);
    }

    // ------------------------------------------------------------ 관리자 화면에서 사용
    private Setting find(String file, String key) {
        for (String category : List.of("enhance", "enchant", "end", "item", "pylon", "game")) {
            for (Setting s : settings(category)) if (s.file().equals(file) && s.key().equals(key)) return s;
        }
        return null;
    }

    /** 정해진 값 중에서 고르는 설정이면 그 목록, 아니면 빈 목록 */
    public List<String> choices(String file, String key) {
        Setting s = find(file, key);
        return s == null || s.kind() != Kind.CHOICE ? List.of() : s.choices();
    }

    /** 범위나 형식을 아는 설정이면 검사해 변환한 값, 모르는 설정이면 null. 잘못된 값이면 IllegalArgumentException */
    public Object check(String file, String key, String raw) {
        Setting s = find(file, key);
        return s == null || s.kind() == Kind.TEXT || s.kind() == Kind.WORLDS ? null : parse(s, raw);
    }

    // ------------------------------------------------------------ 실행
    public void build(Commands node, String category, String permission) {
        Argument<String> input = Arguments.greedy("항목과 값")
                .suggests(ctx -> complete(category, ctx.args())).optional(sender -> "");
        node.description("설정 보기와 변경").permission(permission).argument(input)
                .executes(ctx -> handle(ctx.sender(), category, ctx.args()));
    }

    private void handle(CommandSender sender, String category, String[] args) {
        List<Setting> all = settings(category);

        // 경로와 정확히 일치하는 앞부분을 찾고, 나머지를 값으로 사용
        for (int n = 1; n <= args.length; n++) {
            String path = String.join(".", Arrays.copyOfRange(args, 0, n)).toLowerCase(Locale.ROOT);
            for (Setting s : all) {
                if (!s.path().equals(path)) continue;
                String value = String.join(" ", Arrays.copyOfRange(args, n, args.length));
                try {
                    if (value.isEmpty()) show(sender, s);
                    else set(sender, category, s, value);
                } catch (IllegalArgumentException e) {
                    Reply.fail(sender, e.getMessage());
                } catch (Exception e) {
                    Reply.fail(sender, "설정 실패: " + e.getMessage());
                }
                return;
            }
        }
        Reply.info(sender, "사용법: /df " + category + " settings <항목...> [값]");
        Reply.info(sender, "항목: " + String.join(", ", next(all, new String[]{""})));
    }

    private void show(CommandSender sender, Setting s) throws Exception {
        YamlConfiguration yaml = load(s.file());
        Object value = s.key().startsWith("schedule:")
                ? entry(yaml, s.key().split(":")[1]).get(s.key().split(":")[2])
                : yaml.get(s.key());
        Reply.title(sender, s.path().replace('.', ' ') + " = " + (value == null ? "(없음)" : value));
    }

    private void set(CommandSender sender, String category, Setting s, String raw) throws Exception {
        Object value = parse(s, raw);
        File file = file(s.file());
        YamlConfiguration yaml = load(s.file());
        String backup = Files.readString(file.toPath(), StandardCharsets.UTF_8);

        if (s.key().startsWith("schedule:")) setSchedule(yaml, s.key().split(":")[1], s.key().split(":")[2], value);
        else if (s.key().startsWith("chances.")) setChance(yaml, s.key(), value);
        else yaml.set(s.key(), value);
        yaml.save(file);

        try {
            apply(category);
        } catch (Exception e) {
            // 적용에 실패하면 파일을 원래대로 되돌림
            Files.writeString(file.toPath(), backup, StandardCharsets.UTF_8);
            apply(category);
            throw e;
        }
        Reply.ok(sender, s.path().replace('.', ' ') + " → " + (raw.equalsIgnoreCase("none") ? "(없음)" : value) + "  (저장 및 적용됨)");
    }

    private void apply(String category) {
        switch (category) {
            case "enhance" -> {
                darkforest.reloadManagedConfig();
                darkforest.enhanceEngine().reload();
                darkforest.enhance().reloadAll();
                darkforest.reloadStatTicker();
            }
            case "enchant" -> {
                darkforest.reloadManagedConfig();
                darkforest.enchant().refreshActive();
                darkforest.enchantEngine().reload();
            }
            case "item" -> {
                darkforest.reloadManagedConfig();
                if (darkforest.materialService() != null) darkforest.materialService().reload();
            }
            case "pylon" -> {
                darkforest.reloadManagedConfig();
                darkforest.reloadPylonTask();
            }
            case "game" -> {
                darkforest.reloadManagedConfig();
                if (darkforest.familyService() != null) darkforest.familyService().refreshOnlineNames();
            }
            case "end" -> {
                darkforest.reloadManagedConfig();
                darkforest.endAccess().reload();
                darkforest.startTasks();
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------ 값 검사
    private static Object parse(Setting s, String raw) {
        String v = raw.trim();
        String low = v.toLowerCase(Locale.ROOT);
        return switch (s.kind()) {
            case BOOL -> {
                if (!low.equals("true") && !low.equals("false")) throw new IllegalArgumentException("true 또는 false 를 입력하세요.");
                yield Boolean.parseBoolean(low);
            }
            case INT, DOUBLE -> number(s, v);
            case CHOICE -> s.choices().stream().filter(c -> c.equalsIgnoreCase(v)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("가능한 값: " + String.join(", ", s.choices())));
            case MATERIAL -> {
                Material m = Material.matchMaterial(v);
                if (m == null || !m.isItem() || m.isAir()) throw new IllegalArgumentException("사용할 수 없는 아이템입니다: " + v);
                yield m.name();
            }
            case SOUND -> fromList(sounds(), low, true, "소리");
            case PARTICLE -> fromList(particles(), low, true, "파티클");
            case ENTITY -> fromList(entities(), low.toUpperCase(Locale.ROOT), false, "몹");
            case DURATION -> {
                if (!low.matches("\\d+|(\\d+[dhms])+")) throw new IllegalArgumentException("예) 30s, 10m, 1h30m");
                yield low;
            }
            case TIME -> {
                try {
                    yield LocalTime.parse(v).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("시각은 HH:mm:ss 형식입니다.");
                }
            }
            case DATETIME -> {
                try {
                    LocalDateTime.parse(v, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                } catch (RuntimeException e) {
                    throw new IllegalArgumentException("형식: yyyy-MM-dd HH:mm:ss");
                }
                yield v;
            }
            case ZONE -> {
                if (!ZoneId.getAvailableZoneIds().contains(v)) throw new IllegalArgumentException("알 수 없는 시간대입니다: " + v);
                yield v;
            }
            case WORLDS -> low.equals("none") ? List.of()
                    : Arrays.stream(v.split("[,\\s]+")).filter(w -> !w.isEmpty()).toList();
            case TEXT -> low.equals("none") ? "" : v;
        };
    }

    private static Object number(Setting s, String v) {
        double d;
        try {
            d = s.kind() == Kind.INT ? Integer.parseInt(v) : Double.parseDouble(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("숫자를 입력하세요.");
        }
        if (!(d >= s.min() && d <= s.max())) {
            throw new IllegalArgumentException("범위: " + trim(s.min()) + " ~ " + trim(s.max()));
        }
        if (s.kind() == Kind.INT) return (int) d;
        return d;
    }

    private static String fromList(List<String> options, String value, boolean allowNone, String what) {
        if (allowNone && value.equals("none")) return "";
        String v = value.startsWith("minecraft:") ? value.substring("minecraft:".length()) : value;
        if (!options.contains(v)) throw new IllegalArgumentException("알 수 없는 " + what + "입니다: " + value);
        return v;
    }

    // ------------------------------------------------------------ 특수 저장
    private static void setChance(YamlConfiguration yaml, String key, Object value) {
        String[] parts = key.split("\\.");   // chances.<단계>.<항목>
        int level = Integer.parseInt(parts[1]);
        var chances = yaml.getConfigurationSection("chances");
        if (chances != null) {
            Pattern range = Pattern.compile("(\\d+)\\s*-\\s*(\\d+)");
            for (String k : chances.getKeys(false)) {
                Matcher m = range.matcher(k);
                if (m.matches() && level >= Integer.parseInt(m.group(1)) && level <= Integer.parseInt(m.group(2))) {
                    throw new IllegalArgumentException("enhance.yml 에 범위 항목 \"" + k + "\" 이 있어 파일에서 직접 수정해야 합니다.");
                }
            }
        }
        String base = "chances." + parts[1];
        if (!yaml.isSet(base) && yaml.getDefaults() != null) {
            var def = yaml.getDefaults().getConfigurationSection(base);
            if (def != null) def.getValues(false).forEach((k, v) -> yaml.set(base + "." + k, v));
        }
        yaml.set(key, value);
    }

    private static Map<Object, Object> entry(YamlConfiguration yaml, String type) {
        for (Map<?, ?> m : yaml.getMapList("end-access.schedules")) {
            if (type.equalsIgnoreCase(String.valueOf(m.get("type")))) return new LinkedHashMap<>(m);
        }
        return new LinkedHashMap<>();
    }

    private static void setSchedule(YamlConfiguration yaml, String type, String field, Object value) {
        List<Map<?, ?>> list = new ArrayList<>(yaml.getMapList("end-access.schedules"));
        Map<Object, Object> target = entry(yaml, type);
        if (target.isEmpty()) {
            target.put("type", type.toUpperCase(Locale.ROOT));
            target.put("enabled", false);
        }
        target.put(field, value);

        // 켜져 있는 스케줄은 저장 전에 전체를 검사 (잘못되면 예외 -> 저장 안 함)
        if (!"false".equalsIgnoreCase(String.valueOf(target.get("enabled")))) {
            try {
                Schedule.parse(target, ZoneId.systemDefault());
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("스케줄이 올바르지 않습니다: " + e.getMessage()
                        + " (먼저 enabled 를 false 로 바꾸고 수정하세요)");
            }
        }

        int index = -1;
        for (int i = 0; i < list.size(); i++) {
            if (type.equalsIgnoreCase(String.valueOf(list.get(i).get("type")))) {
                index = i;
                break;
            }
        }
        if (index < 0) list.add(target);
        else list.set(index, target);
        yaml.set("end-access.schedules", list);
    }

    // ------------------------------------------------------------ 파일
    private File file(String path) {
        File file = new File(plugin.getDataFolder(), path);
        if (!file.exists()) plugin.saveResource(path, false);
        return file;
    }

    /** 문법 오류가 있으면 예외 (빈 설정으로 덮어쓰는 것을 방지) */
    private YamlConfiguration load(String path) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Configs.keepComments(Files.readString(file(path).toPath(), StandardCharsets.UTF_8)));
        try (InputStream in = plugin.getResource(path)) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        }
        return yaml;
    }

    // ------------------------------------------------------------ 자동 완성
    /** previous 는 "settings" 뒤에 이미 입력한 단어들 */
    private List<String> complete(String category, String[] previous) {
        String[] args = Arrays.copyOf(previous, previous.length + 1);
        args[previous.length] = ""; // 입력 중인 단어는 SnowLib이 걸러 냄
        List<Setting> all = settings(category);

        for (int n = 1; n < args.length; n++) {
            String path = String.join(".", Arrays.copyOfRange(args, 0, n)).toLowerCase(Locale.ROOT);
            for (Setting s : all) {
                if (!s.path().equals(path)) continue;
                // 값 자리: 여러 단어를 받는 TEXT / WORLDS 가 아니면 첫 단어만 완성
                if (args.length - n > 1 && s.kind() != Kind.WORLDS) return new ArrayList<>();
                return values(s).stream().limit(MAX_SUGGESTIONS).toList();
            }
        }
        return next(all, args);
    }

    /** 입력한 경로 다음에 올 수 있는 단어들 */
    private static List<String> next(List<Setting> all, String[] args) {
        String done = String.join(".", Arrays.copyOfRange(args, 0, args.length - 1)).toLowerCase(Locale.ROOT);
        String prefix = done.isEmpty() ? "" : done + ".";
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return new ArrayList<>(all.stream()
                .map(Setting::path)
                .filter(p -> p.startsWith(prefix))
                .map(p -> p.substring(prefix.length()).split("\\.")[0])
                .filter(p -> p.startsWith(typed))
                .distinct()
                .toList());
    }

    private static List<String> values(Setting s) {
        return switch (s.kind()) {
            case BOOL -> List.of("true", "false");
            case CHOICE -> s.choices();
            case MATERIAL -> Arrays.stream(Material.values())
                    .filter(m -> !m.name().startsWith("LEGACY_") && m.isItem() && !m.isAir())
                    .map(Material::name).sorted().toList();
            case SOUND -> withNone(sounds());
            case PARTICLE -> withNone(particles());
            case ENTITY -> entities();
            case DURATION -> List.of("30s", "10m", "1h", "3h", "1d");
            case TIME -> List.of("00:00:00", "12:00:00", "19:00:00", "20:00:00");
            case DATETIME -> List.of(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")));
            case ZONE -> ZoneId.getAvailableZoneIds().stream().sorted().toList();
            case WORLDS -> withNone(Bukkit.getWorlds().stream().map(World::getName).toList());
            case TEXT -> List.of("none");
            case INT, DOUBLE -> List.of(trim(s.min()), trim(s.max()));
        };
    }

    private static List<String> withNone(List<String> list) {
        List<String> out = new ArrayList<>();
        out.add("none");
        out.addAll(list);
        return out;
    }

    private static List<String> sounds() {
        return Snow.get().lookup().soundKeys().stream().map(key -> key.startsWith("minecraft:") ? key.substring(10) : key).sorted().toList();
    }

    private static List<String> particles() {
        // 블록/색상 같은 추가 데이터가 필요한 파티클은 현재 코드로 재생할 수 없어 제외
        List<String> out = new ArrayList<>();
        for (Particle p : Registry.PARTICLE_TYPE) {
            var key = Keys.of(p);
            if (p.getDataType() == Void.class) out.add(key.getKey());
        }
        out.sort(null);
        return out;
    }

    private static List<String> entities() {
        return Arrays.stream(EntityType.values())
                .filter(t -> t != EntityType.PLAYER && t != EntityType.UNKNOWN && t.isSpawnable() && t.isAlive())
                .map(EntityType::name).sorted().toList();
    }

    private static String trim(double d) {
        return d == Math.floor(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

}
