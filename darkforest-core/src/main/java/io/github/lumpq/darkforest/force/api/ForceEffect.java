package io.github.lumpq.darkforest.force.api;

import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceConfig;
import io.github.lumpq.darkforest.force.lore.LoreContext;
import io.github.lumpq.darkforest.force.lore.LoreRenderer;
import io.github.lumpq.darkforest.force.lore.LoreSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.logging.Logger;

/**
 * 강화 효과(능력치/특수 능력)의 공통 부모. 직접 상속하지 말고 ForceStat / ForceSkill 을 상속하세요.
 * 설정 파일: plugins/Darkforest/force/{folder}/{id}.yml (없으면 owner 플러그인 jar 의 defaultResource 를 복사)
 * <p>
 * yml 구조
 *   lore:    (선택) 이 효과의 lore 기본 설정 - name, unit, line, locked-line, decimals, scale, show, description
 *   targets: 그룹별 설정. 키 = items.yml 그룹 이름 (groups: [...] 로 여러 그룹 지정, "*" = 전체)
 *     <키>.lore: (선택) 그룹별 lore override
 *     그 외 단순 값(숫자/문자/불린)은 전부 lore 치환자(<키>)로 쓸 수 있음
 */
public abstract class ForceEffect {
    private static final EquipmentSlot[] SCAN = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.BODY};

    /** targets 항목에서 공통 처리되는 키 (params 로 노출하지 않음) */
    private static final Set<String> RESERVED = Set.of(
            "groups", "enabled", "level", "from-level", "to-level", "total", "levels", "slots", "lore");

    private final Plugin owner;
    private final String id;
    private volatile boolean enabled = true;
    private volatile Map<String, Binding> bindings = Map.of();

    protected ForceEffect(Plugin owner, String id) {
        this.owner = owner;
        this.id = id;
    }

    public final Plugin owner() { return owner; }
    public final String id() { return id; }
    /** config.yml registry 에서 켜져 있는지 */
    public final boolean enabled() { return enabled; }
    final void setEnabled(boolean enabled) { this.enabled = enabled; }

    /** force/ 아래 폴더: "attributes" 또는 "skills" */
    public abstract String folder();

    /** owner jar 안의 기본 설정 파일 경로 (null 이면 기본 파일 없음) */
    public String defaultResource() { return "force/" + folder() + "/" + id + ".yml"; }

    /** level/from-level 을 생략했을 때의 발동 단계 (음수 = 아이템 최대 강화) */
    protected int defaultMinLevel() { return 1; }

    /** 설정 파일 최상단 값을 읽을 때 (설정이 다시 로드될 때마다 호출) */
    protected void onConfigLoad(ConfigurationSection root) { }

    /** targets.<키> 항목에서 효과별 추가 설정을 읽어 반환 -> Active.settings() 로 전달됨 */
    protected Object parseSettings(ConfigurationSection entry) { return null; }

    /** yml 에 lore 설정이 없을 때의 기본 lore 설정. 외부 효과는 여기서 이름/설명을 제공하면 됩니다 */
    protected LoreSpec defaultLore() {
        return new LoreSpec(true, id, null, null, "", 2, 1.0, List.of(), null, null);
    }

    /**
     * 아이템 lore 에 들어갈 줄들. 기본 구현은 force.yml 의 lore 설정 + 이 효과의 lore 설정을 사용합니다.
     * 오버라이드하면 줄 구성을 완전히 직접 만들 수 있습니다. (빈 목록을 반환하면 표시 안 함)
     */
    public List<Component> loreLines(LoreContext ctx) {
        return LoreRenderer.defaultLines(this, ctx);
    }

    /** 플러그인 종료/등록 해제 시 정리 */
    public void onUnload() { }

    // ------------------------------------------------------------ 설정 로드
    final void load(ConfigurationSection root, Logger log) {
        onConfigLoad(root);
        LoreSpec rootLore = LoreSpec.parse(root.getConfigurationSection("lore")).over(defaultLore());

        Map<String, Binding> map = new HashMap<>();
        ConfigurationSection targets = root.getConfigurationSection("targets");
        if (targets != null) {
            for (String key : targets.getKeys(false)) {
                ConfigurationSection e = targets.getConfigurationSection(key);
                if (e == null) continue;
                try {
                    List<String> groups = e.isList("groups") ? e.getStringList("groups") : List.of(key);
                    int min = minLevelOf(e);
                    Curve curve = Curve.parse(e, min < 0 ? 1 : min);
                    List<EquipmentSlot> slots = new ArrayList<>();
                    for (String s : e.getStringList("slots")) slots.add(slotOf(s));
                    Object settings = parseSettings(e);
                    boolean on = e.getBoolean("enabled", true);
                    Map<String, Object> params = params(e);
                    LoreSpec lore = LoreSpec.parse(e.getConfigurationSection("lore")).over(rootLore);
                    for (String g : groups) {
                        map.put(g, new Binding(g, on, min, curve, List.copyOf(slots), settings, params, lore));
                    }
                } catch (RuntimeException ex) {
                    log.warning("[" + id + "] targets." + key + " 설정 오류: " + ex.getMessage());
                }
            }
        }
        bindings = map;
    }

    private static Map<String, Object> params(ConfigurationSection e) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : e.getKeys(false)) {
            if (RESERVED.contains(k)) continue;
            Object v = e.get(k);
            if (v instanceof Number || v instanceof String || v instanceof Boolean) out.put(k, v);
        }
        return Collections.unmodifiableMap(out);
    }

    private int minLevelOf(ConfigurationSection e) {
        if (e.isString("level")) {
            String s = e.getString("level", "max").trim();
            return s.equalsIgnoreCase("max") ? -1 : Integer.parseInt(s);
        }
        if (e.isInt("level")) return e.getInt("level");
        if (e.contains("from-level")) return e.getInt("from-level");
        return defaultMinLevel();
    }

    private static EquipmentSlot slotOf(String s) {
        String n = s.trim().toUpperCase(Locale.ROOT);
        switch (n) {
            case "MAINHAND", "MAIN_HAND" -> n = "HAND";
            case "OFFHAND" -> n = "OFF_HAND";
            default -> { }
        }
        return EquipmentSlot.valueOf(n);
    }

    // ------------------------------------------------------------ 조회
    /** 이 효과가 설정에서 참조하는 그룹 이름들 ("*" 포함 가능). 설정 검증용 */
    public final Set<String> groups() { return Collections.unmodifiableSet(bindings.keySet()); }

    /** 그룹의 설정(없으면 "*" 설정). 활성 여부와 무관하게 반환하며 없으면 null */
    public final Binding bindingFor(String group) {
        Binding b = bindings.get(group);
        return b != null ? b : bindings.get("*");
    }

    /** 아이템에서 이 효과가 활성화돼 있으면 Active, 아니면 null (장착 위치는 검사하지 않음) */
    public final Active active(ItemStack item) {
        ForceConfig.Rule rule = Force.ruleOf(item);
        return rule == null ? null : active(rule, Force.getLevel(item));
    }

    public final Active active(ForceConfig.Rule rule, int level) {
        return activeFor(rule.name(), rule.maxLevel(), level);
    }

    /** 그룹 이름 + 강화 단계로 조회 (투사체에 기록된 정보 등) */
    public final Active activeForGroup(String group, int level) {
        ForceConfig.Rule rule = Force.config().ruleByName(group);
        return activeFor(group, rule != null ? rule.maxLevel() : Force.config().maxLevel(), level);
    }

    private Active activeFor(String group, int max, int level) {
        if (!enabled || level <= 0 || !ForceApiEngine.isActive()) return null;   // config.yml force.enabled: false 면 전부 꺼짐
        Binding b = bindingFor(group);
        if (b == null || !b.enabled()) return null;
        if (level < b.minLevelFor(max)) return null;
        return new Active(this, b, level, b.curve().at(level, max));
    }

    /** 엔티티가 장착 중인(올바른 위치의) 장비 중 이 효과가 활성화된 것들 */
    public final List<Active> activeOn(LivingEntity entity) {
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return List.of();
        List<Active> out = null;
        for (EquipmentSlot slot : SCAN) {
            ItemStack it = eq.getItem(slot);
            Active a = active(it);
            if (a != null && a.binding().allows(slot, it.getType())) {
                if (out == null) out = new ArrayList<>();
                out.add(a);
            }
        }
        return out == null ? List.of() : out;
    }
}
