package io.github.lumpq.darkforest.core;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.DarkforestProvider;
import io.github.lumpq.darkforest.core.auth.AuthListener;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.NameTagPackets;
import io.github.lumpq.darkforest.core.avatar.AvatarListener;
import io.github.lumpq.darkforest.core.avatar.AvatarManager;
import io.github.lumpq.darkforest.core.avatar.AvatarMenuListener;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.common.CommonConfig;
import io.github.lumpq.darkforest.core.config.ConfigFiles;
import io.github.lumpq.darkforest.core.cost.CostRegistryImpl;
import io.github.lumpq.darkforest.core.enchant.EnchantApiImpl;
import io.github.lumpq.darkforest.core.enchant.EnchantEngine;
import io.github.lumpq.darkforest.core.enhance.EnhanceApiImpl;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.core.enhance.engine.JoinListener;
import io.github.lumpq.darkforest.core.enhance.engine.ProjectileTagListener;
import io.github.lumpq.darkforest.core.enhance.engine.StatTicker;
import io.github.lumpq.darkforest.core.family.FamilyNetherListener;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.game.GameRuleModule;
import io.github.lumpq.darkforest.core.game.ender.DragonListener;
import io.github.lumpq.darkforest.core.game.ender.DragonSkills;
import io.github.lumpq.darkforest.core.game.ender.EndAccess;
import io.github.lumpq.darkforest.core.game.ender.EndListener;
import io.github.lumpq.darkforest.core.game.nether.NetherListener;
import io.github.lumpq.darkforest.core.game.world.WorldSettingsListener;
import io.github.lumpq.darkforest.core.pack.Pack;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.core.version.VersionBridge;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.logging.Level;

/** {@link Darkforest} 구현입니다. 모든 기능 모듈을 보관하고 시작·갱신·종료를 담당합니다. */
public final class DarkforestImpl implements Darkforest, Listener {
    private final JavaPlugin plugin;
    private final VersionBridge bridge;
    private final Pack pack = new Pack();
    private final Common common;
    private final CommonConfig commonConfig;
    private final CostRegistryImpl costs;
    private final EnhanceEngine enhanceEngine;
    private final EnhanceApiImpl enhance;
    private final EnchantEngine enchantEngine;
    private final EnchantApiImpl enchant;
    private final NameTagPackets nameTagPackets = new NameTagPackets();

    private AuthService auth;
    private FamilyService families;
    private AvatarManager avatars;
    private GameRuleModule gameRules;
    private WorldSettingsListener worldSettings;
    private EndAccess access;
    private EndListener endListener;
    private DragonSkills dragonSkills;
    private NetherListener netherListener;
    private StatTicker statTicker;
    private Scheduler.TaskHandle endTask;
    private Scheduler.TaskHandle netherTask;
    private Scheduler.TaskHandle statTask;

    public DarkforestImpl(JavaPlugin plugin, VersionBridge bridge) {
        this.plugin = plugin;
        this.bridge = bridge;
        common = new Common(plugin);
        commonConfig = new CommonConfig(plugin);
        enhanceEngine = new EnhanceEngine(this);
        costs = new CostRegistryImpl(plugin, () -> {
            if (enhanceEngine.config() != null) enhanceEngine.reloadCosts(false);
        });
        enhance = new EnhanceApiImpl(this, enhanceEngine);
        enchantEngine = new EnchantEngine(this);
        enchant = new EnchantApiImpl(plugin, enchantEngine);
    }

    public static DarkforestImpl get() {
        return (DarkforestImpl) DarkforestProvider.get();
    }

    @Override public EnhanceApiImpl enhance() { return enhance; }
    @Override public EnchantApiImpl enchant() { return enchant; }
    @Override public CostRegistryImpl costs() { return costs; }

    public JavaPlugin plugin() { return plugin; }
    public VersionBridge bridge() { return bridge; }
    public Pack pack() { return pack; }
    public Common common() { return common; }
    public CommonConfig commonConfig() { return commonConfig; }
    public EnhanceEngine enhanceEngine() { return enhanceEngine; }
    public EnchantEngine enchantEngine() { return enchantEngine; }
    public NameTagPackets nameTagPackets() { return nameTagPackets; }

    // 아래 모듈은 시작에 실패했거나 아직 시작하지 않았으면 null
    public AuthService auth() { return auth; }
    public FamilyService families() { return families; }
    public AvatarManager avatars() { return avatars; }
    public GameRuleModule gameRules() { return gameRules; }
    public EndAccess access() { return access; }

    // ------------------------------------------------------------ 시작
    public void startGameRules() {
        gameRules = new GameRuleModule(this);
        listen(gameRules);
        gameRules.start();
    }

    public void startWorldSettings() {
        worldSettings = new WorldSettingsListener(this);
        listen(worldSettings);
        worldSettings.applyToLoadedWorlds();
    }

    public void startAuth() {
        auth = new AuthService(this);
        families = new FamilyService(this, auth);
        families.load();
        listen(new FamilyNetherListener(this));
        auth.start();
        listen(new AuthListener(this, auth));
    }

    public void startAvatars() {
        avatars = new AvatarManager(this, auth);
        avatars.start();
        listen(new AvatarListener(avatars));
        listen(new AvatarMenuListener(avatars));
    }

    public void startStatEngine() {
        listen(new ProjectileTagListener(enhance));
        listen(new JoinListener(this));
        statTicker = new StatTicker(plugin, enhance);
        listen(statTicker);
        reloadStatTicker();
    }

    public void startEndNether() {
        access = new EndAccess(this);
        endListener = new EndListener(this, access);
        dragonSkills = new DragonSkills(this);
        netherListener = new NetherListener(this);
        listen(endListener);
        listen(new DragonListener(this, access));
        listen(netherListener);
        startTasks();
    }

    private void listen(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    // ------------------------------------------------------------ 반복 작업
    /** 엔드/네더 반복 작업을 (다시) 시작합니다. */
    public void startTasks() {
        stopTasks();
        if (access != null && endListener != null && dragonSkills != null) {
            Runnable accessTick = guarded("엔드 접근", access::tick);
            Runnable areaTick = guarded("엔드 구역", endListener::tick);
            Runnable skillTick = guarded("드래곤 스킬", dragonSkills::tick);
            endTask = Scheduler.runGlobalTimer(plugin, () -> {
                accessTick.run();
                areaTick.run();
                skillTick.run();
            }, 20L, 20L);
        }
        if (netherListener != null) {
            long interval = Math.max(1L, plugin.getConfig().getLong("nether-fire.check-interval-ticks", 20L));
            netherTask = Scheduler.runGlobalTimer(plugin, guarded("네더 화염", netherListener::tick), interval, interval);
        }
    }

    private void stopTasks() {
        if (endTask != null) { endTask.cancel(); endTask = null; }
        if (netherTask != null) { netherTask.cancel(); netherTask = null; }
    }

    /** 강화 설정의 장비 검사 주기를 다시 적용합니다. */
    public void reloadStatTicker() {
        if (statTicker == null) return;
        if (statTask != null) statTask.cancel();
        statTask = Scheduler.runGlobalTimer(plugin, statTicker, 1L, Math.max(1L, enhanceEngine.config().statTickInterval()));
    }

    /** 반복 작업이 매번 실패해도 콘솔이 도배되지 않도록 첫 번째와 이후 300번째마다만 기록합니다. */
    private Runnable guarded(String name, Runnable body) {
        return new Runnable() {
            private long failures;

            @Override
            public void run() {
                try {
                    body.run();
                } catch (RuntimeException | LinkageError e) {
                    if (failures++ % 300 == 0) {
                        plugin.getLogger().log(Level.SEVERE, name + " 주기 작업 오류 (누적 " + failures + "회)", e);
                    }
                }
            }
        };
    }

    // ------------------------------------------------------------ 설정 / 메시지
    /** config.yml 과 기능별 YAML 파일을 다시 읽습니다. */
    public void reloadManagedConfig() {
        try {
            plugin.reloadConfig();
            ConfigFiles.loadMain(plugin, plugin.getConfig());
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("분할 설정 파일 로드 실패: " + e.getMessage(), e);
        }
    }

    public void reloadWorldSettings() {
        if (worldSettings != null) worldSettings.applyToLoadedWorlds();
    }

    /** end.yml 의 messages 항목을 보냅니다. 비어 있으면 보내지 않습니다. */
    public void send(CommandSender to, String key, TagResolver... resolvers) {
        String body = plugin.getConfig().getString("messages." + key, "");
        if (body.isBlank()) return;
        String prefix = plugin.getConfig().getString("messages.prefix", "");
        TextUtil.send(to, MiniMessage.miniMessage().deserialize(prefix + body, resolvers));
    }

    // ------------------------------------------------------------ 종료
    /** 애드온이 꺼지면 그 애드온이 등록한 효과, 비용 종류, lore 요소를 해제합니다. */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) enhance.unregisterAll(event.getPlugin());
    }

    /** 모든 모듈을 정리합니다. 한 단계가 실패해도 나머지는 계속합니다. */
    public void shutdown() {
        safely("반복 작업", this::stopTasks);
        safely("능력치 검사 작업", () -> { if (statTask != null) statTask.cancel(); });
        safely("이름표 패킷", () -> nameTagPackets.unregister(plugin));
        safely("게임룰", () -> { if (gameRules != null) gameRules.stop(); });
        safely("아바타", () -> { if (avatars != null) avatars.shutdown(); });
        safely("디스코드 인증", () -> { if (auth != null) auth.shutdown(); });
        safely("능력치 검사", () -> { if (statTicker != null) statTicker.shutdown(); });
        safely("강화 API", enhance::shutdown);
        safely("비용 종류", costs::clear);
        safely("리소스팩", pack::shutdown);
    }

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "종료 정리 실패 (" + what + ")", e);
        }
    }
}
