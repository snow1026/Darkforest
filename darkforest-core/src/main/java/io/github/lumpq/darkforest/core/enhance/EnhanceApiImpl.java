package io.github.lumpq.darkforest.core.enhance;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.config.Configs;
import io.github.lumpq.darkforest.core.cost.CostSpec;
import io.github.lumpq.darkforest.core.enhance.lore.LoreParser;
import io.github.lumpq.darkforest.core.enhance.lore.LoreRenderer;
import io.github.lumpq.darkforest.cost.CostEntry;
import io.github.lumpq.darkforest.enhance.*;
import io.github.lumpq.darkforest.enhance.lore.LoreContext;
import io.github.lumpq.darkforest.enhance.lore.LoreSection;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** 강화 API 구현입니다. 효과 등록과 설정 상태를 관리하고, 아이템 처리는 {@link EnhanceEngine}에 맡깁니다. */
public final class EnhanceApiImpl implements EnhanceApi {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final EnhanceEngine engine;
    private final Map<String, EnhanceStat> stats = new LinkedHashMap<>();
    private final Map<String, EnhanceSkill> skills = new LinkedHashMap<>();
    private final Map<EnhanceEffect, EffectStateImpl> states = new ConcurrentHashMap<>();
    private final NamespacedKey groupKey;
    private final NamespacedKey levelKey;
    private final NamespacedKey skillsKey;
    private final NamespacedKey extraKey;
    private static final String ABILITIES = "abilities.yml";
    private YamlConfiguration abilities;
    private volatile boolean active;
    private EnhanceGui gui;

    public EnhanceApiImpl(DarkforestImpl darkforest, EnhanceEngine engine) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.engine = engine;
        groupKey = new NamespacedKey(plugin, "launch_group");
        levelKey = new NamespacedKey(plugin, "launch_level");
        skillsKey = new NamespacedKey(plugin, "launch_skills");
        extraKey = new NamespacedKey(plugin, "launch_extra");
    }

    public void gui(EnhanceGui value) { gui = value; }

    /** config.yml 의 enhance.enabled 를 다시 읽어 적용 */
    public void refreshActive() {
        active = engine.config() != null && plugin.getConfig().getBoolean("enhance.enabled", true);
    }

    public void shutdown() {
        for (EnhanceEffect effect : all()) unregister(effect);
        active = false;
    }

    // ------------------------------------------------------------ 아이템
    @Override public boolean isActive() { return active; }
    @Override public boolean isEnhanceable(ItemStack item) { return engine.isEnhanceable(item); }
    @Override public int level(ItemStack item) { return engine.getLevel(item); }
    @Override public int maxLevel() { return engine.config().maxLevel(); }
    @Override public EnhanceRule rule(ItemStack item) { return engine.ruleOf(item); }
    @Override public EnhanceRule rule(String group) { return engine.config().ruleByName(group); }
    @Override public boolean refreshLore(ItemStack item) { return engine.refresh(item); }

    @Override
    public int maxLevel(ItemStack item) {
        EnhanceRule rule = engine.ruleOf(item);
        return rule != null ? rule.maxLevel() : 0;
    }

    @Override
    public EnhanceChance chance(ItemStack item) {
        EnhanceConfig.Rule rule = engine.ruleOf(item);
        int level = engine.getLevel(item);
        return rule == null || level >= rule.maxLevel() ? null : engine.chance(rule, level + 1);
    }

    @Override
    public List<CostEntry> costs(ItemStack item) {
        EnhanceConfig.Rule rule = engine.ruleOf(item);
        int level = engine.getLevel(item);
        return rule == null || level >= rule.maxLevel() ? List.of()
                : engine.costs().costsFor(rule, level + 1).stream().map(CostSpec::entry).toList();
    }

    @Override
    public void open(Player player) { gui.open(player); }

    @Override
    public void setLevel(ItemStack item, int level) {
        if (engine.isEnhanceable(item)) engine.setLevel(item, level);
    }

    @Override
    public List<EquippedItem> equipped(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return List.of();
        boolean player = entity instanceof Player;
        List<EquippedItem> out = null;
        for (EquipmentSlot slot : EffectStateImpl.SLOTS) {
            if (player && slot == EquipmentSlot.BODY) continue;
            ItemStack item = equipment.getItem(slot);
            EnhanceRule rule = engine.ruleOf(item);
            if (rule == null) continue;
            int level = engine.getLevel(item);
            if (level <= 0) continue;
            if (out == null) out = new ArrayList<>();
            out.add(new EquippedItem(slot, item, rule, level));
        }
        return out == null ? List.of() : out;
    }

    // ------------------------------------------------------------ 효과 등록
    @Override public void registerStat(EnhanceStat stat) { register(stats, stat); }
    @Override public void registerSkill(EnhanceSkill skill) { register(skills, skill); }
    @Override public Collection<EnhanceStat> stats() { return Collections.unmodifiableCollection(stats.values()); }
    @Override public Collection<EnhanceSkill> skills() { return Collections.unmodifiableCollection(skills.values()); }
    @Override public EnhanceStat stat(String id) { return stats.get(id); }
    @Override public EnhanceSkill skill(String id) { return skills.get(id); }

    @Override
    public EffectState state(EnhanceEffect effect) {
        EffectStateImpl state = states.get(effect);
        return state != null ? state : new EffectStateImpl(this, effect);
    }

    private <T extends EnhanceEffect> void register(Map<String, T> map, T effect) {
        if (map.putIfAbsent(effect.id(), effect) != null) {
            throw new IllegalArgumentException("이미 등록된 강화 효과 id: " + effect.id());
        }
        EffectStateImpl state = new EffectStateImpl(this, effect);
        states.put(effect, state);
        configure(effect, state);
        if (effect instanceof Listener listener) {
            Bukkit.getPluginManager().registerEvents(listener, effect.owner());
        }
    }

    @Override
    public void unregister(EnhanceEffect effect) {
        // 같은 ID의 다른 인스턴스를 잘못 해제하지 않도록 등록된 객체인지 확인
        boolean removed;
        if (effect instanceof EnhanceStat stat) {
            removed = stats.get(stat.id()) == stat;
            if (removed) stats.remove(stat.id());
        } else if (effect instanceof EnhanceSkill skill) {
            removed = skills.get(skill.id()) == skill;
            if (removed) skills.remove(skill.id());
        } else {
            return;
        }
        if (!removed) return;
        if (effect instanceof Listener listener) HandlerList.unregisterAll(listener);
        effect.onUnload();
        states.remove(effect);
    }

    @Override
    public void unregisterAll(Plugin owner) {
        for (EnhanceEffect effect : all()) if (effect.owner() == owner) unregister(effect);
        LoreParser.unregisterAll(owner);
        LoreRenderer.unregisterAll(owner);
        darkforest.costs().releaseAll(owner);
    }

    private List<EnhanceEffect> all() {
        List<EnhanceEffect> list = new ArrayList<>(stats.values());
        list.addAll(skills.values());
        return list;
    }

    // ------------------------------------------------------------ lore
    @Override
    public void registerLorePlaceholder(Plugin owner, String name, Function<LoreContext, String> function) {
        LoreParser.register(owner, name, function);
    }

    @Override
    public void registerLoreSection(Plugin owner, String name, LoreSection section) {
        LoreRenderer.registerSection(owner, name, section);
    }

    @Override
    public List<String> defaultLoreLines(EnhanceEffect effect, LoreContext context) {
        return LoreRenderer.defaultLines(engine, effect, context);
    }

    // ------------------------------------------------------------ 투사체
    @Override
    public void tagLaunch(AbstractArrow arrow, ItemStack weapon, boolean extra) {
        if (weapon == null) return;
        EnhanceRule rule = engine.ruleOf(weapon);
        int level = engine.getLevel(weapon);
        if (rule == null || level <= 0) return;
        List<String> activeSkills = new ArrayList<>();
        for (EnhanceSkill skill : skills.values()) {
            if (skill.active(rule, level) != null) activeSkills.add(skill.id());
        }
        PersistentDataContainer pdc = arrow.getPersistentDataContainer();
        pdc.set(groupKey, PersistentDataType.STRING, rule.name());
        pdc.set(levelKey, PersistentDataType.INTEGER, level);
        pdc.set(skillsKey, PersistentDataType.STRING, String.join(",", activeSkills));
        pdc.set(extraKey, PersistentDataType.BYTE, (byte) (extra ? 1 : 0));
        for (EnhanceStat stat : stats.values()) {
            if (stat.enabled()) stat.tagProjectile(arrow, weapon);
        }
    }

    @Override
    public void handleLaunch(AbstractArrow arrow, LivingEntity shooter, ItemStack weapon) {
        tagLaunch(arrow, weapon, false);
        for (EnhanceStat stat : stats.values()) {
            if (stat.enabled()) stat.onLaunch(shooter, arrow, weapon);
        }
    }

    @Override
    public LaunchInfo launchInfo(Projectile projectile) {
        PersistentDataContainer pdc = projectile.getPersistentDataContainer();
        String group = pdc.get(groupKey, PersistentDataType.STRING);
        if (group == null) return null;
        String ids = pdc.getOrDefault(skillsKey, PersistentDataType.STRING, "");
        return new LaunchInfo(group, pdc.getOrDefault(levelKey, PersistentDataType.INTEGER, 0),
                ids.isEmpty() ? Set.of() : Set.copyOf(List.of(ids.split(","))),
                pdc.getOrDefault(extraKey, PersistentDataType.BYTE, (byte) 0) == 1);
    }

    // ------------------------------------------------------------ 설정
    @Override
    public void reloadAll() {
        refreshActive();
        abilities = darkforest.configs().load(ABILITIES);
        states.forEach(this::configure);
        engine.reloadCosts(true);
    }

    private void configure(EnhanceEffect effect, EffectStateImpl state) {
        FileConfiguration main = plugin.getConfig();
        String section = effect instanceof EnhanceStat ? "stats" : "skills";
        boolean def = effect.owner() == plugin || main.getBoolean("registry.auto-enable-external", true);
        state.enabled(main.getBoolean("registry." + section + "." + effect.id(), def));

        ConfigurationSection settings = effect.owner() == plugin ? builtin(effect) : external(effect);
        try {
            state.load(settings, plugin.getLogger());
        } catch (RuntimeException e) {
            plugin.getLogger().warning("[" + effect.id() + "] 설정 로드 실패: " + e.getMessage());
            return;
        }
        validateGroups(effect, state);
    }

    /** 내장 효과는 abilities.yml 한 파일에서 읽음 */
    private ConfigurationSection builtin(EnhanceEffect effect) {
        if (abilities == null) abilities = darkforest.configs().load(ABILITIES);
        ConfigurationSection section = Configs.section(abilities, effect.folder() + "." + effect.id());
        return section == null ? new YamlConfiguration() : section;
    }

    /** 애드온 효과는 애드온이 제공하는 기본 설정을 enhance/<attributes|skills>/<id>.yml 로 복사해 사용 */
    private ConfigurationSection external(EnhanceEffect effect) {
        File file = new File(plugin.getDataFolder(), "enhance/" + effect.folder() + "/" + effect.id() + ".yml");
        if (!file.exists()) copyDefault(effect, file);
        YamlConfiguration yaml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        applyDefaults(effect, yaml);
        return yaml;
    }

    /** 서버의 설정 파일에 빠진 키는 jar 안의 기본값으로 대체 (파일은 수정하지 않음) */
    private static void applyDefaults(EnhanceEffect effect, YamlConfiguration yaml) {
        try (InputStream in = defaultConfig(effect)) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException ignored) { }
    }

    private void copyDefault(EnhanceEffect effect, File target) {
        try (InputStream in = defaultConfig(effect)) {
            if (in == null) return;
            Files.createDirectories(target.getParentFile().toPath());
            Files.copy(in, target.toPath());
        } catch (IOException e) {
            plugin.getLogger().warning("[" + effect.id() + "] 기본 설정 파일 복사 실패: " + e.getMessage());
        }
    }

    private static InputStream defaultConfig(EnhanceEffect effect) {
        String path = effect.defaultResource();
        return path == null ? null : effect.owner().getResource(path);
    }

    /** targets 에 items.yml 에 없는 그룹 이름(오타 등)이 있으면 경고 */
    private void validateGroups(EnhanceEffect effect, EffectState state) {
        if (engine.config() == null) return;
        for (String group : state.groups()) {
            if (!group.equals("*") && engine.config().ruleByName(group) == null) {
                plugin.getLogger().warning("[" + effect.id() + "] targets 에 items.yml 에 없는 그룹이 있습니다: " + group);
            }
        }
    }
}
