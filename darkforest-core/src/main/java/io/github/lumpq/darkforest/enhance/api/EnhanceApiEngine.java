package io.github.lumpq.darkforest.enhance.api;

import io.github.lumpq.darkforest.common.cost.CostRegistry;
import io.github.lumpq.darkforest.common.cost.CostType;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.Enhance;
import io.github.lumpq.darkforest.enhance.EnhanceConfig;
import io.github.lumpq.darkforest.enhance.lore.LoreParser;
import io.github.lumpq.darkforest.enhance.lore.LoreRenderer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.function.Function;

/**
 * 다크포레스트 강화 효과 API.
 * 외부 플러그인은 EnhanceStat / EnhanceSkill 을 상속해서 만든 뒤 registerStat / registerSkill 로 등록하면 됩니다.
 * 그 밖에: 강화 비용 종류(registerCostType), lore 치환자(registerLorePlaceholder), lore 섹션(registerLoreSection),
 * 강화 이벤트(api.event.EnhanceEvent / EnhancedEvent)
 * (plugin.yml 에 depend: [Darkforest] 필요. 등록한 플러그인이 꺼지면 자동으로 해제됩니다)
 */
public final class EnhanceApiEngine {

    /** 장착 중인 강화 장비 한 칸 */
    public record Equipped(EquipmentSlot slot, ItemStack item, EnhanceConfig.Rule rule, int level) {}

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.BODY};

    private static final Map<String, EnhanceStat> STATS = new LinkedHashMap<>();
    private static final Map<String, EnhanceSkill> SKILLS = new LinkedHashMap<>();

    private static Plugin plugin;
    private static volatile boolean active = true;
    private static NamespacedKey K_GROUP, K_LEVEL, K_SKILLS, K_EXTRA;

    private EnhanceApiEngine() {}

    public static void init(Plugin p) {
        plugin = p;
        EnhanceRuntime.install(new EnhanceRuntime() {
            @Override public boolean isActive() { return EnhanceApiEngine.isActive(); }
            @Override public EnhanceRule ruleOf(ItemStack item) { return toApiRule(Enhance.ruleOf(item)); }
            @Override public int level(ItemStack item) { return Enhance.getLevel(item); }
            @Override public EnhanceRule ruleByName(String group) { return toApiRule(Enhance.config().ruleByName(group)); }
            @Override public int maxLevel() { return Enhance.config().maxLevel(); }
            @Override public LaunchInfo launchInfo(Projectile projectile) { return EnhanceApiEngine.launchInfo(projectile); }
            @Override public EquipmentSlot naturalSlot(Material material) { return EnhanceApiEngine.naturalSlot(material); }
            @Override public List<net.kyori.adventure.text.Component> defaultLoreLines(EnhanceEffect effect, LoreContext context) {
                return LoreRenderer.defaultLines(effect, context);
            }
        });
        K_GROUP = new NamespacedKey(p, "launch_group");
        K_LEVEL = new NamespacedKey(p, "launch_level");
        K_SKILLS = new NamespacedKey(p, "launch_skills");
        K_EXTRA = new NamespacedKey(p, "launch_extra");
        Bukkit.getPluginManager().registerEvents(new PluginWatcher(), p);
        refreshActive();
    }

    // ------------------------------------------------------------ 전체 on/off (config.yml enhance.enabled)
    /** false 면 강화 창, 능력치, 특수 능력이 전부 꺼져 바닐라로 동작합니다. (이미 강화된 아이템은 그대로 유지) */
    public static boolean isActive() { return active; }

    /** config.yml 의 enhance.enabled 를 다시 읽어 적용 */
    public static void refreshActive() {
        active = plugin.getConfig().getBoolean("enhance.enabled", true);
    }

    /** 외부 플러그인이 꺼지면 그 플러그인이 등록한 효과/비용/lore 요소를 자동으로 해제 */
    private static final class PluginWatcher implements Listener {
        @EventHandler
        public void onDisable(PluginDisableEvent e) {
            if (e.getPlugin() != plugin) unregisterAll(e.getPlugin());
        }
    }

    public static void shutdown() {
        for (EnhanceEffect e : all()) unregister(e);
        CostRegistry.clear();
    }

    // ------------------------------------------------------------ 간편 조회 (아이템 강화 정보)
    public static boolean isEnhanceable(ItemStack item) { return Enhance.isEnhanceable(item); }

    public static int getLevel(ItemStack item) { return Enhance.getLevel(item); }

    /** 강화 단계를 직접 설정 (lore 도 함께 갱신). 강화할 수 없는 아이템이면 아무것도 하지 않음 */
    public static void setLevel(ItemStack item, int level) {
        if (Enhance.isEnhanceable(item)) Enhance.setLevel(item, level);
    }

    /** 아이템의 최대 강화 단계 (강화할 수 없으면 0) */
    public static int maxLevel(ItemStack item) {
        EnhanceConfig.Rule r = Enhance.ruleOf(item);
        return r != null ? r.maxLevel() : 0;
    }

    // ------------------------------------------------------------ 능력치 / 특수 능력 등록
    public static void registerStat(EnhanceStat stat) { register(STATS, stat); }
    public static void registerSkill(EnhanceSkill skill) { register(SKILLS, skill); }

    private static <T extends EnhanceEffect> void register(Map<String, T> map, T effect) {
        if (map.containsKey(effect.id())) {
            throw new IllegalArgumentException("이미 등록된 강화 효과 id: " + effect.id());
        }
        map.put(effect.id(), effect);
        configure(effect);
        if (effect instanceof Listener l) {
            Bukkit.getPluginManager().registerEvents(l, effect.owner());
        }
    }

    public static void unregister(EnhanceEffect effect) {
        if (effect instanceof EnhanceStat) STATS.remove(effect.id());
        else SKILLS.remove(effect.id());
        if (effect instanceof Listener l) HandlerList.unregisterAll(l);
        effect.onUnload();
    }

    public static void unregisterAll(Plugin owner) {
        for (EnhanceEffect e : all()) if (e.owner() == owner) unregister(e);
        boolean costs = CostRegistry.unregisterAll(owner);
        LoreParser.unregisterAll(owner);
        LoreRenderer.unregisterAll(owner);
        if (costs && Enhance.config() != null) Enhance.reloadCosts(false);
    }

    private static List<EnhanceEffect> all() {
        List<EnhanceEffect> list = new ArrayList<>(STATS.values());
        list.addAll(SKILLS.values());
        return list;
    }

    public static Collection<EnhanceStat> stats() { return Collections.unmodifiableCollection(STATS.values()); }
    public static Collection<EnhanceSkill> skills() { return Collections.unmodifiableCollection(SKILLS.values()); }
    public static EnhanceStat stat(String id) { return STATS.get(id); }
    public static EnhanceSkill skill(String id) { return SKILLS.get(id); }

    // ------------------------------------------------------------ 강화 비용 종류
    /**
     * costs.yml 의 type 으로 쓸 수 있는 비용 종류를 등록 (예: 다른 플러그인의 포인트, 재화 등).
     * 같은 등록소를 랜덤 인챈트(enchant/enchant.yml)도 사용하므로 두 시스템에서 모두 쓸 수 있습니다.
     */
    public static void registerCostType(CostType type) {
        CostRegistry.register(type);
        if (Enhance.config() != null) Enhance.reloadCosts(false);
    }

    public static void unregisterCostType(String id) {
        if (CostRegistry.unregister(id) && Enhance.config() != null) Enhance.reloadCosts(false);
    }

    public static CostType costType(String id) { return CostRegistry.get(id); }
    public static Collection<CostType> costTypes() { return CostRegistry.all(); }

    /** config.yml registry.costs 에서 켜져 있는지 */
    public static boolean costEnabled(CostType type) { return CostRegistry.enabled(type); }

    // ------------------------------------------------------------ lore 확장
    /** lore 템플릿에서 <name> 으로 쓸 수 있는 치환자를 등록 (반환 문자열은 MiniMessage 로 해석됨) */
    public static void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> fn) {
        LoreParser.register(owner, name, fn);
    }

    /** enhance.yml 의 lore.layout 에 이름을 적어 배치할 수 있는 lore 섹션을 등록 */
    public static void registerLoreSection(Plugin owner, String name, io.github.lumpq.darkforest.enhance.api.lore.LoreRenderer.Section section) {
        LoreRenderer.registerSection(owner, name, section);
    }

    /** 아이템의 lore 를 현재 설정으로 다시 만든다. 바뀌었으면 true */
    public static boolean refreshLore(ItemStack item) { return Enhance.refresh(item); }

    // ------------------------------------------------------------ 설정
    /** config.yml registry + enhance/attributes, enhance/skills + costs.yml 다시 읽기 */
    public static void reloadAll() {
        refreshActive();
        for (EnhanceEffect e : all()) configure(e);
        Enhance.reloadCosts(true);
    }

    private static void configure(EnhanceEffect e) {
        FileConfiguration main = plugin.getConfig();
        String section = e instanceof EnhanceStat ? "stats" : "skills";
        boolean def = e.owner() == plugin || main.getBoolean("registry.auto-enable-external", true);
        e.configureEnabled(main.getBoolean("registry." + section + "." + e.id(), def));

        File file = new File(plugin.getDataFolder(), "enhance/" + e.folder() + "/" + e.id() + ".yml");
        if (!file.exists() && resourceOf(e) != null) copyDefault(e, file);
        YamlConfiguration yaml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        applyDefaults(e, yaml);
        try {
            e.loadConfiguration(yaml, plugin.getLogger());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[" + e.id() + "] 설정 로드 실패: " + ex.getMessage());
            return;
        }
        validateGroups(e);
    }

    /** 서버의 설정 파일에 빠진 키는 jar 안의 기본값으로 대체 (파일은 수정하지 않음) */
    private static void applyDefaults(EnhanceEffect e, YamlConfiguration yaml) {
        String resource = resourceOf(e);
        if (resource == null) return;
        try (InputStream in = e.owner().getResource(resource)) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
    }

    /** 기본 설정 리소스 */
    private static String resourceOf(EnhanceEffect e) {
        String path = e.defaultResource();
        if (path == null) return null;
        return hasResource(e, path) ? path : null;
    }

    private static boolean hasResource(EnhanceEffect e, String path) {
        try (InputStream in = e.owner().getResource(path)) {
            return in != null;
        } catch (IOException ignored) {
            return false;
        }
    }

    /** targets 에 items.yml 에 없는 그룹 이름(오타 등)이 있으면 경고 */
    private static void validateGroups(EnhanceEffect e) {
        EnhanceConfig cfg = Enhance.config();
        if (cfg == null) return;
        for (String g : e.groups()) {
            if (!g.equals("*") && cfg.ruleByName(g) == null) {
                plugin.getLogger().warning("[" + e.id() + "] targets 에 items.yml 에 없는 그룹이 있습니다: " + g);
            }
        }
    }

    private static void copyDefault(EnhanceEffect e, File target) {
        try (InputStream in = e.owner().getResource(resourceOf(e))) {
            if (in == null) return;

            File parent = target.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
                throw new IOException("디렉터리 생성 실패: " + parent);
            }

            Files.copy(in, target.toPath());
        } catch (IOException ex) {
            plugin.getLogger().warning("[" + e.id() + "] 기본 설정 파일 복사 실패: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------ 장비
    /** 아이템의 기본 장착 위치 (무기/도구 = 메인핸드) */
    public static EquipmentSlot naturalSlot(Material m) {
        String n = m.name();
        if (n.endsWith("_HELMET")) return EquipmentSlot.HEAD;
        if (n.endsWith("_CHESTPLATE") || n.equals("ELYTRA")) return EquipmentSlot.CHEST;
        if (n.endsWith("_LEGGINGS")) return EquipmentSlot.LEGS;
        if (n.endsWith("_BOOTS")) return EquipmentSlot.FEET;
        if (n.endsWith("_HORSE_ARMOR") || n.endsWith("_NAUTILUS_ARMOR")) return EquipmentSlot.BODY;
        return EquipmentSlot.HAND;
    }

    /** 장착 중인 강화 아이템(1강 이상)만 한 번에 수집 (틱 처리용) */
    public static List<Equipped> equipped(LivingEntity entity) {
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) return List.of();
        boolean player = entity instanceof Player;
        List<Equipped> out = null;
        for (EquipmentSlot slot : SLOTS) {
            if (player && slot == EquipmentSlot.BODY) continue;
            ItemStack it = eq.getItem(slot);
            if (it.getType().isAir()) continue;
            EnhanceConfig.Rule rule = Enhance.ruleOf(it);
            if (rule == null) continue;
            int lv = Enhance.getLevel(it);
            if (lv <= 0) continue;
            if (out == null) out = new ArrayList<>();
            out.add(new Equipped(slot, it, rule, lv));
        }
        return out == null ? List.of() : out;
    }

    // ------------------------------------------------------------ 투사체 기록
    /** 발사 순간의 강화 정보를 투사체에 기록 (extra = 투사체 개수 증가로 생긴 추가 투사체) */
    public static void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
        if (weapon == null) return;
        EnhanceConfig.Rule rule = Enhance.ruleOf(weapon);
        int level = Enhance.getLevel(weapon);
        if (rule == null || level <= 0) return;

        List<String> active = new ArrayList<>();
        for (EnhanceSkill s : SKILLS.values()) {
            if (s.active(toApiRule(rule), level) != null) active.add(s.id());
        }
        PersistentDataContainer pdc = arrow.getPersistentDataContainer();
        pdc.set(K_GROUP, PersistentDataType.STRING, rule.name());
        pdc.set(K_LEVEL, PersistentDataType.INTEGER, level);
        pdc.set(K_SKILLS, PersistentDataType.STRING, String.join(",", active));
        pdc.set(K_EXTRA, PersistentDataType.BYTE, (byte) (extra ? 1 : 0));

        for (EnhanceStat stat : STATS.values()) {
            if (stat.enabled()) stat.tagProjectile(arrow, weapon);
        }
    }

    /** 일반 발사 처리: 기록 + 각 능력치의 onLaunch 호출 */
    public static void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
        tagLaunch(arrow, weapon, false);
        for (EnhanceStat stat : STATS.values()) {
            if (stat.enabled()) stat.onLaunch(shooter, arrow, weapon);
        }
    }

    public static LaunchInfo launchInfo(Projectile projectile) {
        PersistentDataContainer pdc = projectile.getPersistentDataContainer();
        String group = pdc.get(K_GROUP, PersistentDataType.STRING);
        if (group == null) return null;
        Integer level = pdc.get(K_LEVEL, PersistentDataType.INTEGER);
        String sk = pdc.getOrDefault(K_SKILLS, PersistentDataType.STRING, "");
        Byte extra = pdc.get(K_EXTRA, PersistentDataType.BYTE);
        Set<String> skills = sk.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(sk.split(",")));
        return new LaunchInfo(group, level == null ? 0 : level, skills, extra != null && extra == 1);
    }

    public static EnhanceRule toApiRule(EnhanceConfig.Rule rule) {
        return rule == null ? null : new EnhanceRule(rule.name(),
                rule.patterns().stream().map(java.util.regex.Pattern::pattern).toList(),
                rule.excludes().stream().map(java.util.regex.Pattern::pattern).toList(), rule.maxLevel());
    }
}
