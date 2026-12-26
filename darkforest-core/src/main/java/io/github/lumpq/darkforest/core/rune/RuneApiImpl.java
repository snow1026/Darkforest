package io.github.lumpq.darkforest.core.rune;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.rune.RuneBook.Worn;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.rune.ActiveRune;
import io.github.lumpq.darkforest.rune.Rune;
import io.github.lumpq.darkforest.rune.RuneApi;
import io.github.lumpq.darkforest.rune.RuneEffect;
import io.github.lumpq.darkforest.rune.RuneElement;
import io.github.lumpq.darkforest.rune.RuneGrade;
import io.github.lumpq.darkforest.rune.RuneSkill;
import io.github.lumpq.darkforest.rune.RuneStatus;
import io.github.lumpq.darkforest.rune.RuneUpgrade;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;

/** {@link RuneApi} 구현입니다. 모듈이 시작되지 않았으면 룬이 없는 것으로 동작합니다. */
public final class RuneApiImpl implements RuneApi {
    private final DarkforestImpl darkforest;
    private final Map<String, RuneEffect> effects = new ConcurrentHashMap<>();

    public RuneApiImpl(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    private RuneService runes() { return darkforest.runeService(); }
    private RuneCombat combat() { return darkforest.runeCombat(); }

    /** @return 설정에 있는 룬. 없으면 null */
    private RuneBook.Rune inner(Rune rune) { return rune == null || runes() == null ? null : runes().book().rune(rune.id()); }

    private static Rune view(RuneBook.Rune rune) { return rune == null ? null : rune.view(); }

    private static RuneElement view(RuneBook.Element element) {
        return new RuneElement(element.id(), element.name(), element.kinds(), element.groups(), element.grades().stream().map(grade -> RuneGrade.valueOf(grade.name())).toList());
    }

    private static int ticks(Duration duration) { return (int) Math.clamp(duration.toMillis() / 50, 0, Integer.MAX_VALUE / 2); }

    // ------------------------------------------------------------ 룬
    @Override public boolean isActive() { return runes() != null && runes().enabled(); }
    @Override public Collection<RuneElement> elements() { return runes() == null ? List.of() : runes().book().elements().stream().map(RuneApiImpl::view).toList(); }
    @Override public RuneElement element(String id) { return elements().stream().filter(element -> element.id().equalsIgnoreCase(id)).findFirst().orElse(null); }
    @Override public Collection<Rune> all() { return runes() == null ? List.of() : runes().book().ids().stream().map(this::find).toList(); }
    @Override public Rune find(String id) { return runes() == null ? null : view(runes().book().rune(id)); }

    @Override
    public Rune next(Rune rune) {
        RuneBook.Rune inner = inner(rune);
        return inner == null ? null : view(inner.next());
    }

    @Override
    public RuneUpgrade upgrade(Rune rune) {
        RuneBook.Rune inner = inner(rune);
        return inner == null || darkforest.altar() == null ? null : darkforest.altar().upgrade(inner);
    }

    @Override
    public List<RuneSkill> skills(Rune rune) {
        RuneBook.Rune inner = inner(rune);
        return inner == null ? List.of() : inner.skills().stream().map(skill -> new RuneSkill(skill.name(), skill.when(), skill.stats().stream().map(stat -> new RuneSkill.Stat(stat[0], stat[1])).toList())).toList();
    }

    // ------------------------------------------------------------ 아이템
    @Override
    public ItemStack create(Rune rune, int amount) {
        RuneBook.Rune inner = inner(rune);
        return inner == null ? null : runes().create(inner, amount);
    }

    @Override
    public boolean give(Player player, Rune rune, int amount) {
        if (inner(rune) == null || amount < 1) return false;
        runes().give(player, rune.id(), amount);
        return true;
    }

    @Override public Rune runeOf(ItemStack item) { return runes() == null ? null : view(runes().runeOf(item)); }
    @Override public Rune engraved(ItemStack item) { return runes() == null ? null : view(runes().engravedRune(item)); }

    @Override
    public boolean canEngrave(ItemStack item, Rune rune) {
        RuneBook.Rune inner = inner(rune);
        return inner != null && runes().fits(inner, item);
    }

    @Override
    public boolean engrave(ItemStack item, Rune rune) {
        if (!canEngrave(item, rune)) return false;
        runes().engrave(item, inner(rune));
        return true;
    }

    @Override public boolean erase(ItemStack item) { return runes() != null && runes().erase(item); }

    @Override
    public boolean openUpgrade(Player player) {
        if (darkforest.altar() == null || !darkforest.altar().enabled()) return false;
        darkforest.altar().open(player, Player::closeInventory);
        return true;
    }

    @Override
    public boolean openEngrave(Player player) {
        if (darkforest.engraver() == null || !darkforest.engraver().enabled()) return false;
        darkforest.engraver().open(player, Player::closeInventory);
        return true;
    }

    // ------------------------------------------------------------ 전투
    private record Active(Worn worn) implements ActiveRune {
        @Override public Rune rune() { return worn.top().view(); }
        @Override public int pieces() { return worn.pieces().size(); }
        @Override public boolean has(String key) { return worn.has(key); }
        @Override public double number(String key) { return worn.top().number(key); }
        @Override public double sum(String key) { return worn.sum(key); }
    }

    @Override
    public ActiveRune active(Player player, String element) {
        Worn worn = combat() == null || !isActive() ? null : combat().worn(player, element.toLowerCase(java.util.Locale.ROOT));
        return worn == null ? null : new Active(worn);
    }

    @Override public Duration combat(Player player) { return combat() == null ? Duration.ZERO : Duration.ofMillis(combat().fighting(player)); }

    @Override
    public List<RuneStatus> statuses(LivingEntity entity) {
        long now = System.currentTimeMillis();
        return combat() == null ? List.of() : combat().badges().of(entity.getUniqueId()).stream().map(badge -> new RuneStatus(badge.id(), Duration.ofMillis(Math.max(0, badge.until() - now)), badge.count(), badge.harmful())).toList();
    }

    @Override public boolean canHarm(Player caster, Entity target) { return combat() != null && combat().force().harmable(caster, target); }
    @Override public List<LivingEntity> enemies(Player caster, Location center, double radius) { return combat() == null || center.getWorld() == null ? List.of() : combat().force().enemies(caster, center, radius); }
    @Override public void damage(Player caster, LivingEntity target, double amount) { if (combat() != null) combat().force().damage(caster, target, amount, true); }
    @Override public void heal(LivingEntity entity, double amount) { if (combat() != null) combat().force().heal(entity, amount); }

    @Override
    public void seal(LivingEntity entity, Duration duration) {
        if (combat() == null || ticks(duration) < 1) return;
        combat().status().seal(entity, ticks(duration));
        combat().badges().put(entity, "sealed", duration.toMillis(), 0);
    }

    @Override public boolean isSealed(LivingEntity entity) { return combat() != null && combat().status().sealed(entity); }
    @Override public void stun(LivingEntity entity, Duration duration) { if (combat() != null) combat().status().hold(entity, ticks(duration)); }

    @Override
    public void weaken(LivingEntity entity, double percent, Duration duration) {
        if (combat() == null || percent <= 0 || ticks(duration) < 1) return;
        combat().status().dull(entity, "api", percent, ticks(duration));
        combat().badges().put(entity, "weakened", duration.toMillis(), 0);
    }

    @Override
    public boolean tryUse(Plugin owner, Player player, String id, Duration duration) {
        return combat() != null && combat().take(player, owner.getName() + ":" + id, duration.toMillis());
    }

    // ------------------------------------------------------------ 효과 등록
    @Override
    public void registerEffect(RuneEffect effect) {
        String id = effect.id();
        if (id == null || !id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("룬 효과 id는 영문 소문자, 숫자, _, - 만 쓸 수 있습니다: " + id);
        if (effects.putIfAbsent(id, effect) != null) throw new IllegalArgumentException("이미 등록된 룬 효과 id: " + id);
        if (runes() != null) runes().reload();
        if (element(id) == null) darkforest.plugin().getLogger().warning("[" + id + "] 룬 효과를 등록했지만 같은 ID의 속성이 runes.yml 에도 기본 설정에도 없습니다.");
        if (effect instanceof Listener listener) Bukkit.getPluginManager().registerEvents(listener, effect.owner());
    }

    @Override
    public void unregister(RuneEffect effect) {
        if (!release(effect)) return;
        if (runes() != null && darkforest.plugin().isEnabled()) runes().reload();
    }

    @Override
    public void unregisterAll(Plugin owner) {
        boolean changed = false;
        for (RuneEffect effect : List.copyOf(effects.values())) if (effect.owner() == owner) changed |= release(effect);
        if (changed && runes() != null && darkforest.plugin().isEnabled()) runes().reload();
    }

    private boolean release(RuneEffect effect) {
        if (effects.get(effect.id()) != effect) return false; // 같은 ID의 다른 인스턴스
        effects.remove(effect.id());
        if (effect instanceof Listener listener) HandlerList.unregisterAll(listener);
        safely(effect, () -> {
            effect.onUnload();
            return null;
        }, null);
        return true;
    }

    public void shutdown() { for (RuneEffect effect : List.copyOf(effects.values())) release(effect); }

    @Override public Collection<RuneEffect> effects() { return Collections.unmodifiableCollection(effects.values()); }
    @Override public RuneEffect effect(String element) { return element == null ? null : effects.get(element); }

    // ------------------------------------------------------------ 애드온의 속성
    /** 애드온이 rune/<id>.yml 로 더한 속성. 서버의 runes.yml 에 같은 속성이 있으면 그것을 씀 */
    private final java.util.Set<String> added = ConcurrentHashMap.newKeySet();

    /** 룬 설정을 다시 읽기 전에 호출. 메모리의 설정에만 더하고 runes.yml 은 고치지 않음 */
    void extend(ConfigurationSection runes) {
        for (String id : List.copyOf(added)) runes.set("elements." + id, null);
        added.clear();
        for (RuneEffect effect : effects.values()) {
            String path = "elements." + effect.id();
            if (runes.isConfigurationSection(path)) continue;
            YamlConfiguration own = external(effect);
            if (own.getKeys(false).isEmpty()) continue;
            for (String key : own.getKeys(true)) if (!own.isConfigurationSection(key)) runes.set(path + "." + key, own.get(key));
            added.add(effect.id());
        }
    }

    /** 처음에는 애드온 JAR의 기본 설정을 복사하고, 서버 파일에 빠진 키는 JAR의 값으로 채움 */
    private YamlConfiguration external(RuneEffect effect) {
        File file = new File(darkforest.plugin().getDataFolder(), "rune/" + effect.id() + ".yml");
        String resource = effect.defaultResource();
        if (!file.exists() && resource != null) try (InputStream in = effect.owner().getResource(resource)) {
            if (in != null) {
                Files.createDirectories(file.getParentFile().toPath());
                Files.copy(in, file.toPath());
            }
        } catch (IOException e) {
            darkforest.plugin().getLogger().warning("[" + effect.id() + "] 기본 설정 파일 복사 실패: " + e.getMessage());
        }
        YamlConfiguration yaml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        if (resource != null) try (InputStream in = effect.owner().getResource(resource)) {
            if (in == null) return yaml;
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String key : defaults.getKeys(true)) if (!defaults.isConfigurationSection(key) && !yaml.contains(key) && !key.startsWith("levels.")) yaml.set(key, defaults.get(key));
            // 등급과 수치는 서버가 일부러 뺐을 수 있으므로 levels 전체가 없을 때만 채움
            if (!yaml.isConfigurationSection("levels") && defaults.isConfigurationSection("levels")) for (String key : defaults.getConfigurationSection("levels").getKeys(true)) if (!defaults.isConfigurationSection("levels." + key)) yaml.set("levels." + key, defaults.get("levels." + key));
        } catch (IOException ignored) { }
        return yaml;
    }

    // ------------------------------------------------------------ 전투에서 호출
    /** 애드온의 오류가 전투를 멈추지 않게 함 */
    private <T> T safely(RuneEffect effect, java.util.function.Supplier<T> action, T fallback) {
        try {
            return action.get();
        } catch (RuntimeException | LinkageError e) {
            darkforest.plugin().getLogger().log(Level.SEVERE, "룬 효과 오류: " + effect.id() + " (" + effect.owner().getName() + ")", e);
            return fallback;
        }
    }

    private static double valid(double multiplier) { return Double.isFinite(multiplier) ? Math.max(0, multiplier) : 1; }
    private static Active one(RuneBook.Rune rune) { return new Active(new Worn(List.of(rune))); }

    /** 효과마다 지닌 룬이 있으면 실행 */
    private void each(Function<String, Worn> worn, java.util.function.BiConsumer<RuneEffect, ActiveRune> action) {
        for (RuneEffect effect : effects.values()) {
            Worn own = worn.apply(effect.id());
            if (own != null) safely(effect, () -> {
                action.accept(effect, new Active(own));
                return null;
            }, null);
        }
    }

    double multiplier(Player player, LivingEntity target, RuneBook.Rune rune) {
        RuneEffect effect = effects.get(rune.element().id());
        return effect == null ? 1 : valid(safely(effect, () -> effect.damageMultiplier(player, target, one(rune)), 1.0));
    }

    double received(Player player, Function<String, Worn> worn) {
        double[] out = {1};
        each(worn, (effect, rune) -> out[0] *= valid(effect.receivedMultiplier(player, rune)));
        return out[0];
    }

    void hit(Player player, LivingEntity target, double damage, RuneBook.Rune rune) {
        RuneEffect effect = effects.get(rune.element().id());
        if (effect != null) safely(effect, () -> {
            effect.onHit(player, target, damage, one(rune));
            return null;
        }, null);
    }

    void hurt(Player player, LivingEntity attacker, double damage, Function<String, Worn> worn) { each(worn, (effect, rune) -> effect.onHurt(player, attacker, damage, rune)); }
    void kill(Player player, LivingEntity victim, Function<String, Worn> worn) { each(worn, (effect, rune) -> effect.onKill(player, victim, rune)); }
    void tick(Player player, Function<String, Worn> worn) { each(worn, (effect, rune) -> effect.onCombatTick(player, rune)); }

    /** 웅크리기 시작했을 때. worn 은 웅크린 채가 아니게 되면 null 을 돌려줌 */
    void focus(Player player, Function<String, Worn> worn) {
        each(worn, (effect, rune) -> {
            int ticks = effect.focusTicks(rune);
            if (ticks > 0) Scheduler.runPlayerLater(darkforest.plugin(), player, () -> {
                if (effects.get(effect.id()) != effect) return; // 그사이 해제됨
                Worn now = worn.apply(effect.id());
                if (now != null) safely(effect, () -> {
                    effect.onFocus(player, new Active(now));
                    return null;
                }, null);
            }, ticks);
        });
    }
}
