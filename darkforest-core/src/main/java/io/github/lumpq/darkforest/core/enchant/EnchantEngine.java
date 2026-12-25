package io.github.lumpq.darkforest.core.enchant;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.common.Feedback;
import io.github.lumpq.darkforest.core.config.ConfigFiles;
import io.github.lumpq.darkforest.core.config.CostFiles;
import io.github.lumpq.darkforest.core.enchant.cost.EnchantCostConfig;
import io.github.lumpq.darkforest.core.util.ItemUtil;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.enchant.AppliedEnchantment;
import io.github.lumpq.darkforest.enchant.EnchantRollResult;
import io.github.lumpq.darkforest.enchant.LockedEnchantment;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 랜덤 인챈트 시스템의 중심 유틸: 설정 로드, 아이템별 상태(슬롯/고정/굴린 횟수) 저장,
 * 굴리기 / 고정 로직, lore, 메시지/사운드/이펙트.
 * (enhance 의 EnhanceEngine 클래스와 같은 역할)
 */
public final class EnchantEngine {
    private static final String FILE = "enchant/enchant.yml";
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();


    /** 아이템별 상태: 슬롯 수, 굴린 횟수, 고정 목록 (키 순서 유지) */
    public record State(int capacity, int rolls, Map<String, LockedEnchantment> locks) {
        public int userLocks() { return (int) locks.values().stream().filter(l -> !l.permanent()).count(); }
        public int permanentLocks() { return locks.size() - userLocks(); }
    }



    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private volatile EnchantConfig config;
    private volatile EnchantCostConfig costs = EnchantCostConfig.EMPTY;
    private final NamespacedKey CAP_KEY;
    private final NamespacedKey ROLLS_KEY;
    private final NamespacedKey LOCKS_KEY;
    private final NamespacedKey LINE_KEY;

    public EnchantEngine(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        CAP_KEY = new NamespacedKey(plugin, "enchant_capacity");
        ROLLS_KEY = new NamespacedKey(plugin, "enchant_rolls");
        LOCKS_KEY = new NamespacedKey(plugin, "enchant_locks");
        LINE_KEY = new NamespacedKey(plugin, "enchant_line");
    }

    public void init() {
        reload();
    }

    /** enchant/enchant.yml 다시 읽기. 실패하면 예외가 나고 기존 설정이 유지됨 */
    public void reload() {
        YamlConfiguration yaml;
        try {
            yaml = ConfigFiles.loadFeature(plugin, FILE, Map.of(
                    "enchant/gui.yml", List.of("gui", "lock-gui"),
                    "enchant/feedback.yml", List.of("sounds", "effects", "messages"),
                    "enchant/display.yml", List.of("display", "item-lore")
            ));
        } catch (Exception e) {
            throw new IllegalStateException("인챈트 설정 파일을 읽지 못했습니다.", e);
        }
        EnchantConfig loaded = EnchantConfig.load(plugin.getLogger(), yaml);
        darkforest.commonConfig().reload();
        YamlConfiguration sharedCosts = CostFiles.loadCosts(plugin);
        EnchantCostConfig c = EnchantCostConfig.load(plugin.getLogger(), sharedCosts.getConfigurationSection("enchant"),
                darkforest.commonConfig(), darkforest.costs(), darkforest.enhanceEngine().costs().items());
        config = loaded;
        costs = c;
    }

    public JavaPlugin plugin() { return plugin; }
    public EnchantConfig config() { return config; }
    public EnchantCostConfig costs() { return costs; }

    // ------------------------------------------------------------ 인챈트 조회
    private Iterable<Enchantment> enchantments() {
        return DarkforestImpl.get().bridge().enchants().enchantments();
    }

    public String keyOf(Enchantment e) {
        NamespacedKey k = DarkforestImpl.get().bridge().enchants().key(e);
        return k.toString();
    }

    public Enchantment enchantmentOf(String key) {
        NamespacedKey k = NamespacedKey.fromString(EnchantConfig.normalizeKey(key));
        return k == null ? null : DarkforestImpl.get().bridge().enchants().enchantment(k);
    }

    public boolean isCurse(String key) { return config().curses().isCurse(key); }

    /** 이 아이템을 랜덤 인챈트할 수 있는지 (재질 규칙 + 활성화된 인챈트가 하나 이상 있음) */
    public boolean isEnchantable(ItemStack item) {
        if (item == null || item.getType().isAir() || !config().items().matches(item.getType())) return false;
        for (Enchantment e : enchantments()) {
            String k = keyOf(e);
            if (config().rule(k).enabled()) return true;
        }
        return false;
    }

    // ------------------------------------------------------------ 상태 저장
    public State state(ItemStack item) {
        int cap = config().count().initial();
        int rolls = 0;
        Map<String, LockedEnchantment> locks = new LinkedHashMap<>();
        if (item != null && item.hasItemMeta()) {
            var pdc = item.getItemMeta().getPersistentDataContainer();
            Integer c = pdc.get(CAP_KEY, PersistentDataType.INTEGER);
            if (c != null) cap = c;
            Integer r = pdc.get(ROLLS_KEY, PersistentDataType.INTEGER);
            if (r != null) rolls = r;
            String raw = pdc.get(LOCKS_KEY, PersistentDataType.STRING);
            if (raw != null && !raw.isEmpty()) {
                for (String part : raw.split(";")) {
                    String[] p = part.split("\\|");
                    if (p.length < 3) continue;
                    try {
                        locks.put(p[0], new LockedEnchantment(p[0], Integer.parseInt(p[1]), p[2].equals("P")));
                    } catch (NumberFormatException ignored) { }
                }
            }
        }
        return new State(Math.max(1, cap), rolls, locks);
    }

    /** 상태 저장 + lore 갱신 */
    public void writeState(ItemStack item, State st) {
        StringBuilder sb = new StringBuilder();
        for (LockedEnchantment l : st.locks().values()) {
            if (!sb.isEmpty()) sb.append(';');
            sb.append(l.key()).append('|').append(l.level()).append('|').append(l.permanent() ? 'P' : 'U');
        }
        List<Component> block = loreBlock(item, st);
        ItemUtil.editMeta(item, meta -> {
            var pdc = meta.getPersistentDataContainer();
            pdc.set(CAP_KEY, PersistentDataType.INTEGER, st.capacity());
            pdc.set(ROLLS_KEY, PersistentDataType.INTEGER, st.rolls());
            if (sb.isEmpty()) pdc.remove(LOCKS_KEY);
            else pdc.set(LOCKS_KEY, PersistentDataType.STRING, sb.toString());

            String old = pdc.get(LINE_KEY, PersistentDataType.STRING);
            List<Component> lore = meta.hasLore() ? new ArrayList<>(TextUtil.lore(meta)) : new ArrayList<>();
            if (old != null && !old.isEmpty()) removeBlock(lore, old);
            if (block.isEmpty()) {
                pdc.remove(LINE_KEY);
            } else {
                pdc.set(LINE_KEY, PersistentDataType.STRING, joinPlain(block));
                if (config().itemLore().top()) lore.addAll(0, block); else lore.addAll(block);
            }
            TextUtil.lore(meta, lore.isEmpty() ? null : lore);
        });
    }

    /** 상태/lore 를 모두 지우고 인챈트도 제거 (관리자용 초기화) */
    public void clear(ItemStack item) {
        for (Enchantment e : new ArrayList<>(item.getEnchantments().keySet())) item.removeEnchantment(e);
        ItemUtil.editMeta(item, meta -> {
            var pdc = meta.getPersistentDataContainer();
            String old = pdc.get(LINE_KEY, PersistentDataType.STRING);
            if (old != null && !old.isEmpty() && meta.hasLore()) {
                List<Component> lore = new ArrayList<>(TextUtil.lore(meta));
                removeBlock(lore, old);
                TextUtil.lore(meta, lore.isEmpty() ? null : lore);
            }
            pdc.remove(CAP_KEY);
            pdc.remove(ROLLS_KEY);
            pdc.remove(LOCKS_KEY);
            pdc.remove(LINE_KEY);
        });
    }

    /** lore 를 현재 설정으로 다시 만든다 */
    public void refreshLore(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return;
        if (item.getItemMeta().getPersistentDataContainer().has(CAP_KEY, PersistentDataType.INTEGER)) {
            writeState(item, state(item));
        }
    }

    // ------------------------------------------------------------ 변수 / 확률
    /** 비용 수식 / 슬롯 확률식에서 쓰는 변수들 (이름은 소문자) */
    public Map<String, Double> vars(ItemStack item, State st, int level) {
        Map<String, Double> v = new HashMap<>();
        v.put("locks", (double) st.userLocks());
        v.put("cursed", (double) st.permanentLocks());
        v.put("rolls", (double) st.rolls());
        v.put("capacity", (double) st.capacity());
        v.put("x", (double) st.capacity());
        v.put("max", (double) config().count().max());
        v.put("enchants", (double) (item == null ? 0 : item.getEnchantments().size()));
        v.put("level", (double) level);
        return v;
    }

    /** 이 아이템의 슬롯이 다음에 늘어날 확률(%). 최대 슬롯이면 0 */
    public double growthChance(ItemStack item, State st) {
        if (st.capacity() >= config().count().max()) return 0;
        return config().count().curve().chance(st.capacity(), vars(item, st, 0));
    }

    /** 굴려서 채워야 하는 슬롯 수 (슬롯 - 고정으로 차지한 슬롯) */
    public int freeSlots(State st) {
        int used = 0;
        for (LockedEnchantment l : st.locks().values()) {
            if (!config().curses().isCurse(l.key()) || config().curses().countTowardCapacity()) used++;
        }
        return Math.max(0, st.capacity() - used);
    }

    // ------------------------------------------------------------ 굴리기
    /**
     * 인챈트를 굴립니다 (비용 처리 없음, 아이템을 직접 수정함).
     * 고정되지 않은 기존 인챈트는 모두 지워지고, 빈 슬롯 수만큼 새로 붙습니다.
     * 이후 저주 판정, 슬롯 확장 판정을 하고 상태/lore 를 저장합니다.
     */
    public EnchantRollResult roll(ItemStack item) {
        EnchantConfig c = config();
        State st = state(item);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        // 1) 고정되지 않은 인챈트 제거, 고정된 인챈트는 레벨 복구
        for (Enchantment e : new ArrayList<>(item.getEnchantments().keySet())) {
            if (!st.locks().containsKey(keyOf(e))) item.removeEnchantment(e);
        }
        for (LockedEnchantment l : st.locks().values()) {
            Enchantment e = enchantmentOf(l.key());
            if (e != null && item.getEnchantmentLevel(e) != l.level()) item.addUnsafeEnchantment(e, l.level());
        }

        // 2) 저주 판정 (각 저주가 독립적으로 chance%)
        List<AppliedEnchantment> curses = new ArrayList<>();
        Map<String, LockedEnchantment> locks = new LinkedHashMap<>(st.locks());
        if (c.curses().enabled()) {
            List<Enchantment> pool = new ArrayList<>();
            for (Enchantment e : enchantments()) {
                String k = keyOf(e);
                if (c.curses().isCurse(k) && c.rule(k).enabled() && item.getEnchantmentLevel(e) == 0) pool.add(e);
            }
            Collections.shuffle(pool, rnd);
            for (Enchantment e : pool) {
                if (c.curses().maxPerRoll() > 0 && curses.size() >= c.curses().maxPerRoll()) break;
                String k = keyOf(e);
                if (rnd.nextDouble() * 100.0 >= c.curses().chance(k)) continue;
                item.addUnsafeEnchantment(e, 1);
                curses.add(new AppliedEnchantment(k, e, 1));
                if (c.curses().permanent()) locks.put(k, new LockedEnchantment(k, 1, true));
            }
        }

        // 3) 일반 인챈트
        State working = new State(st.capacity(), st.rolls(), locks);
        int need = freeSlots(working);
        List<AppliedEnchantment> added = pick(item, need);
        for (AppliedEnchantment a : added) item.addUnsafeEnchantment(a.enchantment(), a.level());

        // 4) 슬롯 확장
        int capBefore = st.capacity();
        int cap = capBefore;
        boolean grew = false;
        if (cap < c.count().max()) {
            double p = c.count().curve().chance(cap, vars(item, new State(cap, st.rolls(), locks), 0));
            if (rnd.nextDouble() * 100.0 < p) {
                cap++;
                grew = true;
                if (c.count().fillImmediately()) {
                    for (AppliedEnchantment a : pick(item, 1)) {
                        item.addUnsafeEnchantment(a.enchantment(), a.level());
                        added.add(a);
                    }
                }
            }
        }

        writeState(item, new State(cap, st.rolls() + 1, locks));
        return new EnchantRollResult(added, curses, grew, capBefore, cap);
    }

    /** 아이템 호환성과 무관하게 가중치 추첨으로 count 개의 서로 충돌하지 않는 인챈트를 고름 */
    private List<AppliedEnchantment> pick(ItemStack item, int count) {
        List<AppliedEnchantment> out = new ArrayList<>();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        List<Enchantment> present = new ArrayList<>(item.getEnchantments().keySet());
        for (int n = 0; n < count; n++) {
            List<Enchantment> cands = new ArrayList<>();
            List<Double> weights = new ArrayList<>();
            double total = 0;
            for (Enchantment e : enchantments()) {
                String k = keyOf(e);
                EnchantConfig.Rule r = config().rule(k);
                if (!r.enabled() || r.weight() <= 0 || config().curses().isCurse(k)) continue;
                boolean clash = false;
                for (Enchantment p : present) {
                    if (p.equals(e) || p.conflictsWith(e) || e.conflictsWith(p)) { clash = true; break; }
                }
                if (clash) continue;
                cands.add(e);
                weights.add(r.weight());
                total += r.weight();
            }
            if (cands.isEmpty()) break;
            double roll = rnd.nextDouble() * total;
            Enchantment chosen = cands.getLast();
            for (int i = 0; i < cands.size(); i++) {
                roll -= weights.get(i);
                if (roll < 0) { chosen = cands.get(i); break; }
            }
            String k = keyOf(chosen);
            AppliedEnchantment a = new AppliedEnchantment(k, chosen, pickLevel(chosen, config().rule(k)));
            out.add(a);
            present.add(chosen);
        }
        return out;
    }

    private int pickLevel(Enchantment e, EnchantConfig.Rule r) {
        int min = Math.max(1, r.minLevel());
        int max = r.maxLevel() > 0 ? r.maxLevel() : e.getMaxLevel();
        if (max < min) max = min;
        if (min == max) return min;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        return switch (config().levels().mode()) {
            case MAX -> max;
            case LOW -> Math.min(rnd.nextInt(min, max + 1), rnd.nextInt(min, max + 1));
            case HIGH -> Math.max(rnd.nextInt(min, max + 1), rnd.nextInt(min, max + 1));
            case WEIGHTED -> {
                double total = 0;
                for (int l = min; l <= max; l++) total += Math.max(0, config().levels().weights().getOrDefault(l, 1.0));
                if (total <= 0) yield rnd.nextInt(min, max + 1);
                double x = rnd.nextDouble() * total;
                for (int l = min; l <= max; l++) {
                    x -= Math.max(0, config().levels().weights().getOrDefault(l, 1.0));
                    if (x < 0) yield l;
                }
                yield max;
            }
            default -> rnd.nextInt(min, max + 1);
        };
    }

    // ------------------------------------------------------------ 고정 / 해제 (비용 처리 없음)
    /** 아이템에 붙어 있는 인챈트를 고정. 붙어 있지 않으면 false */
    public boolean lock(ItemStack item, Enchantment e, boolean permanent) {
        int level = item.getEnchantmentLevel(e);
        if (level <= 0) return false;
        State st = state(item);
        Map<String, LockedEnchantment> locks = new LinkedHashMap<>(st.locks());
        String k = keyOf(e);
        locks.put(k, new LockedEnchantment(k, level, permanent));
        writeState(item, new State(st.capacity(), st.rolls(), locks));
        return true;
    }

    /** 고정 해제. 고정되어 있지 않으면 false (영구 고정도 이 메서드로는 해제 가능 - 권한 검사는 호출자가) */
    public boolean unlock(ItemStack item, Enchantment e) {
        State st = state(item);
        Map<String, LockedEnchantment> locks = new LinkedHashMap<>(st.locks());
        if (locks.remove(keyOf(e)) == null) return false;
        writeState(item, new State(st.capacity(), st.rolls(), locks));
        return true;
    }

    public void setCapacity(ItemStack item, int capacity) {
        State st = state(item);
        writeState(item, new State(Math.clamp(capacity, 1, Math.max(config().count().max(), 1)), st.rolls(), st.locks()));
    }

    // ------------------------------------------------------------ 표시
    /** "날카로움 IV" 형태의 이름 (설정의 display 형식) */
    public Component enchantLine(Enchantment e, int level) {
        String key = keyOf(e);
        String fmt = isCurse(key) ? config().display().curse() : config().display().normal();
        return Common.mm(fmt, enchantTags(e, level));
    }

    public TagResolver enchantTags(Enchantment e, int level) {
        Component lvl = e.getMaxLevel() == 1 && level == 1 ? Component.empty()
                : level >= 1 && level <= 10 ? Component.translatable("enchantment.level." + level)
                : Component.text(level);
        return TagResolver.resolver(
                Placeholder.component("enchant", Component.translatable("enchantment." + keyOf(e).replace(':', '.'))),
                Placeholder.component("level", lvl),
                Placeholder.unparsed("level-number", String.valueOf(level)));
    }

    /** 아이템에 붙어 있는 인챈트 목록 줄들 (고정 표시 포함) */
    public List<Component> enchantLines(ItemStack item, State st) {
        List<Component> out = new ArrayList<>();
        List<Map.Entry<Enchantment, Integer>> list = new ArrayList<>(item.getEnchantments().entrySet());
        list.sort(Comparator.comparing((Map.Entry<Enchantment, Integer> en) -> isCurse(keyOf(en.getKey()))).thenComparing(en -> keyOf(en.getKey())));
        for (Map.Entry<Enchantment, Integer> en : list) {
            LockedEnchantment l = st.locks().get(keyOf(en.getKey()));
            Component line = enchantLine(en.getKey(), en.getValue());
            if (l != null) {
                String mark = l.permanent() ? config().display().permanentMark() : config().display().lockedMark();
                line = Common.mm(mark + " ").append(line);
            }
            out.add(line);
        }
        return out;
    }

    private List<Component> loreBlock(ItemStack item, State st) {
        EnchantConfig.ItemLore il = config().itemLore();
        if (!il.enabled()) return List.of();
        TagResolver res = TagResolver.resolver(
                Placeholder.unparsed("enchants", String.valueOf(item.getEnchantments().size())),
                Placeholder.unparsed("capacity", String.valueOf(st.capacity())),
                Placeholder.unparsed("max", String.valueOf(config().count().max())),
                Placeholder.unparsed("rolls", String.valueOf(st.rolls())),
                Placeholder.unparsed("locked", String.valueOf(st.locks().size())));
        List<Component> out = new ArrayList<>();
        for (String line : slotLines(il.lines())) {
            if (line.trim().equals("<lock-list>")) {
                for (LockedEnchantment l : st.locks().values()) {
                    Enchantment e = enchantmentOf(l.key());
                    if (e == null) continue;
                    out.add(Common.mm(l.permanent() ? il.permanentLine() : il.lockLine(), enchantTags(e, l.level())));
                }
                continue;
            }
            out.add(Common.mm(line, res));
        }
        return out;
    }

    /** display.show-slot-count: false 면 슬롯 수(<capacity>)가 들어간 줄을 뺌 */
    List<String> slotLines(List<String> lines) {
        if (config().display().showSlotCount()) return lines;
        return lines.stream().filter(l -> !l.contains("<capacity>")).toList();
    }

    private String joinPlain(List<Component> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(PLAIN.serialize(lines.get(i)));
        }
        return sb.toString();
    }

    /** 저장해 둔 블록과 같은 줄들이 연속으로 있으면 통째로 제거 */
    private void removeBlock(List<Component> lore, String stored) {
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

    // ------------------------------------------------------------ 메시지 / 사운드 / 이펙트
    /** 공통 치환자 (item 은 null 가능) */
    public TagResolver placeholders(Player p, ItemStack item, State st, TagResolver... extra) {
        List<TagResolver> l = new ArrayList<>();
        l.add(Placeholder.unparsed("player", p.getName()));
        l.add(item != null ? Placeholder.component("item", TextUtil.effectiveName(item)) : Placeholder.unparsed("item", ""));
        l.add(Placeholder.unparsed("capacity", String.valueOf(st == null ? config().count().initial() : st.capacity())));
        l.add(Placeholder.unparsed("max", String.valueOf(config().count().max())));
        l.add(Placeholder.unparsed("rolls", String.valueOf(st == null ? 0 : st.rolls())));
        l.add(Placeholder.unparsed("locked", String.valueOf(st == null ? 0 : st.locks().size())));
        l.add(Placeholder.unparsed("enchants", String.valueOf(item == null ? 0 : item.getEnchantments().size())));
        l.add(Placeholder.unparsed("max-locks", String.valueOf(config().lock().maxLocks())));
        l.addAll(Arrays.asList(extra));
        return TagResolver.resolver(l);
    }

    public void send(Player p, String key, TagResolver res, int level) {
        Feedback.send(plugin, p, config().messages().get(key), res, level);
    }

    public void play(Player p, String key) {
        Feedback.play(p, config().sounds().containsKey(key) ? config().sounds().get(key)
                : darkforest.commonConfig().sound(key));
    }

    public void effect(Player p, String key, Location block) {
        Feedback.effect(p, config().effects().get(key), block, darkforest.commonConfig());
    }

    /** 슬롯 확장 알림. 슬롯 수를 숨기는 설정이면 개수 없는 메시지(messages.roll-grew-hidden)를 사용 */
    public void sendGrew(Player p, TagResolver res, int capacity) {
        if (config().display().showSlotCount()) {
            send(p, "roll-grew", res, capacity);
            return;
        }
        Feedback.Msg m = config().messages().get("roll-grew-hidden");
        if (m == null) m = new Feedback.Msg("<green>인챈트 슬롯이 늘어났습니다!", null, null, null, null, 0);
        Feedback.send(plugin, p, m, res, capacity);
    }
}
