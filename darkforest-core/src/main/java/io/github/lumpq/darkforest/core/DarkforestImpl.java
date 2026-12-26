package io.github.lumpq.darkforest.core;

import io.github.lumpq.darkforest.core.hud.Hud;
import io.github.lumpq.darkforest.core.materials.DismantleGui;
import io.github.lumpq.darkforest.core.common.gui.ClickSounds;
import io.github.lumpq.darkforest.core.materials.MaterialApiImpl;
import io.github.lumpq.darkforest.core.materials.MaterialService;
import io.github.lumpq.darkforest.core.rune.RuneAltar;
import io.github.lumpq.darkforest.core.rune.RuneApiImpl;
import io.github.lumpq.darkforest.core.rune.RuneCombat;
import io.github.lumpq.darkforest.core.rune.RuneEngraver;
import io.github.lumpq.darkforest.core.rune.RuneLoot;
import io.github.lumpq.darkforest.core.rune.RuneService;
import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.DarkforestProvider;
import io.github.lumpq.darkforest.core.admin.Alerts;
import io.github.lumpq.darkforest.core.admin.AuditLog;
import io.github.lumpq.darkforest.core.admin.Maintenance;
import io.github.lumpq.darkforest.core.admin.MiningWatch;
import io.github.lumpq.darkforest.core.admin.PlayerRecords;
import io.github.lumpq.darkforest.core.admin.ServerWatch;
import io.github.lumpq.darkforest.core.admin.StorageAudit;
import io.github.lumpq.darkforest.core.backup.FamilyRestore;
import io.github.lumpq.darkforest.core.council.FamilyBoard;
import io.github.lumpq.darkforest.core.council.VoteService;
import io.github.lumpq.darkforest.core.team.PauseListener;
import io.github.lumpq.darkforest.core.auth.AuthListener;
import io.github.lumpq.darkforest.core.auth.DiscordAdvice;
import io.github.lumpq.darkforest.core.auth.AuthService;
import io.github.lumpq.darkforest.core.auth.NameTagPackets;
import io.github.lumpq.darkforest.core.avatar.AvatarApiImpl;
import io.github.lumpq.darkforest.core.avatar.AvatarListener;
import io.github.lumpq.darkforest.core.avatar.AvatarManager;
import io.github.lumpq.darkforest.core.backup.BackupService;
import io.github.lumpq.darkforest.core.avatar.AvatarMenuListener;
import io.github.lumpq.darkforest.core.common.Common;
import io.github.lumpq.darkforest.core.common.CommonConfig;
import io.github.lumpq.darkforest.core.config.Configs;
import io.github.lumpq.darkforest.core.cost.CostRegistryImpl;
import io.github.lumpq.darkforest.core.enchant.EnchantApiImpl;
import io.github.lumpq.darkforest.core.enchant.EnchantEngine;
import io.github.lumpq.darkforest.core.enhance.EnhanceApiImpl;
import io.github.lumpq.darkforest.core.enhance.EnhanceEngine;
import io.github.lumpq.darkforest.core.enhance.engine.JoinListener;
import io.github.lumpq.darkforest.core.enhance.engine.ProjectileTagListener;
import io.github.lumpq.darkforest.core.enhance.engine.StatTicker;
import io.github.lumpq.darkforest.core.family.FamilyApiImpl;
import io.github.lumpq.darkforest.core.family.FamilyListener;
import io.github.lumpq.darkforest.core.family.FamilyNetherListener;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.game.GameRuleModule;
import io.github.lumpq.darkforest.core.game.ItemRules;
import io.github.lumpq.darkforest.core.game.ServerHours;
import io.github.lumpq.darkforest.core.game.ender.*;
import io.github.lumpq.darkforest.core.game.nether.NetherListener;
import io.github.lumpq.darkforest.core.game.world.WorldSettingsListener;
import io.github.lumpq.darkforest.core.item.ItemApiImpl;
import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.pylon.PylonApiImpl;
import io.github.lumpq.darkforest.core.pylon.PylonListener;
import io.github.lumpq.darkforest.core.pylon.PylonMenus;
import io.github.lumpq.darkforest.core.pylon.PylonService;
import io.github.lumpq.darkforest.core.rules.RuleService;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.team.BedListener;
import io.github.lumpq.darkforest.core.team.GameApiImpl;
import io.github.lumpq.darkforest.core.team.GameListener;
import io.github.lumpq.darkforest.core.team.GameService;
import io.github.lumpq.darkforest.core.text.Mini;
import io.github.lumpq.darkforest.core.text.Var;
import io.github.lumpq.darkforest.core.texture.Textures;
import io.github.lumpq.darkforest.core.util.TextUtil;
import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.snowlib.scheduler.SnowTask;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

/** {@link Darkforest} 구현입니다. 모든 기능 모듈을 보관하고 시작·갱신·종료를 담당합니다. */
public final class DarkforestImpl implements Darkforest, Listener {
    private final JavaPlugin plugin;
    private final VersionBridge bridge;
    private final PlatformBridge platform;
    private final Configs configs;
    private final Textures textures;
    private final Common common;
    private final CommonConfig commonConfig;
    private final CostRegistryImpl costs;
    private final EnhanceEngine enhanceEngine;
    private final EnhanceApiImpl enhance;
    private final EnchantEngine enchantEngine;
    private final EnchantApiImpl enchant;
    private final NameTagPackets nameTagPackets = new NameTagPackets();
    private final ItemApiImpl items = new ItemApiImpl(this);
    private final FamilyApiImpl families = new FamilyApiImpl(this);
    private final AvatarApiImpl avatars = new AvatarApiImpl(this);
    private final EndApiImpl end = new EndApiImpl(this);
    private final GameApiImpl game = new GameApiImpl(this);
    private final PylonApiImpl pylons = new PylonApiImpl(this);
    private final RuneApiImpl runes = new RuneApiImpl(this);
    private final MaterialApiImpl materials = new MaterialApiImpl(this);

    private AuthService auth;
    private FamilyService familyService;
    private GameService gameService;
    private PylonService pylonService;
    private PylonMenus pylonMenus;
    private SnowTask pylonTask;
    private AvatarManager avatarManager;
    private GameRuleModule gameRules;
    private WorldSettingsListener worldSettings;
    private EndAccess endAccess;
    private ServerHours hours;
    private BackupService backups;
    private RuleService rules;
    private ItemRules itemRules;
    private Alerts alerts;
    private AuditLog audit;
    private PlayerRecords records;
    private Maintenance maintenance;
    private MiningWatch mining;
    private ServerWatch watch;
    private StorageAudit storageAudit;
    private VoteService votes;
    private MaterialService materialService;
    private RuneService runeService;
    private RuneEngraver engraver;
    private RuneAltar altar;
    private DismantleGui dismantle;
    private RuneCombat runeCombat;
    private Hud hud;
    private FamilyBoard board;
    private FamilyRestore familyRestore;
    private EndListener endListener;
    private DragonSkills dragonSkills;
    private NetherListener netherListener;
    private StatTicker statTicker;
    private SnowTask endTask;
    private SnowTask netherTask;
    private SnowTask statTask;

    public DarkforestImpl(JavaPlugin plugin, PlatformBridge platform, VersionBridge bridge) {
        this.plugin = plugin;
        this.platform = platform;
        this.bridge = bridge;
        configs = new Configs(plugin);
        textures = new Textures(plugin);
        common = new Common(plugin);
        commonConfig = new CommonConfig(this);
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
    @Override public ItemApiImpl items() { return items; }
    @Override public FamilyApiImpl families() { return families; }
    @Override public AvatarApiImpl avatars() { return avatars; }
    @Override public EndApiImpl end() { return end; }
    @Override public GameApiImpl game() { return game; }
    @Override public PylonApiImpl pylons() { return pylons; }
    @Override public RuneApiImpl runes() { return runes; }
    @Override public MaterialApiImpl materials() { return materials; }

    public JavaPlugin plugin() { return plugin; }
    public VersionBridge bridge() { return bridge; }
    public PlatformBridge platform() { return platform; }
    public Configs configs() { return configs; }
    public Textures textures() { return textures; }
    public Common common() { return common; }
    public CommonConfig commonConfig() { return commonConfig; }
    public EnhanceEngine enhanceEngine() { return enhanceEngine; }
    public EnchantEngine enchantEngine() { return enchantEngine; }
    public NameTagPackets nameTagPackets() { return nameTagPackets; }

    // 아래 모듈은 시작에 실패했거나 아직 시작하지 않았으면 null
    public AuthService auth() { return auth; }
    public FamilyService familyService() { return familyService; }
    public GameService gameService() { return gameService; }
    public PylonService pylonService() { return pylonService; }
    public PylonMenus pylonMenus() { return pylonMenus; }
    public AvatarManager avatarManager() { return avatarManager; }
    public GameRuleModule gameRules() { return gameRules; }
    public EndAccess endAccess() { return endAccess; }
    public ServerHours hours() { return hours; }
    public BackupService backups() { return backups; }
    public RuleService rules() { return rules; }
    public ItemRules itemRules() { return itemRules; }
    public Alerts alerts() { return alerts; }
    public AuditLog audit() { return audit; }
    public PlayerRecords records() { return records; }
    public Maintenance maintenance() { return maintenance; }
    public MiningWatch mining() { return mining; }
    public ServerWatch watch() { return watch; }
    public StorageAudit storageAudit() { return storageAudit; }
    public VoteService votes() { return votes; }
    public MaterialService materialService() { return materialService; }
    public RuneService runeService() { return runeService; }
    public RuneEngraver engraver() { return engraver; }
    public RuneAltar altar() { return altar; }
    public DismantleGui dismantle() { return dismantle; }
    public RuneCombat runeCombat() { return runeCombat; }
    public Hud hud() { return hud; }
    public FamilyBoard board() { return board; }
    public FamilyRestore familyRestore() { return familyRestore; }

    // ------------------------------------------------------------ 시작
    public void startGameRules() {
        gameRules = new GameRuleModule(this);
        listen(gameRules);
        gameRules.start();
    }

    public void startWorldSettings() {
        alerts = new Alerts(this);
        audit = new AuditLog(this);
        listen(audit);
        records = new PlayerRecords(this);
        listen(records);
        maintenance = new Maintenance(this);
        listen(maintenance);
        mining = new MiningWatch(this);
        listen(mining);
        watch = new ServerWatch(this);
        watch.start();
        Scheduler.runGlobalTimer(plugin, guarded("관리자 알림", alerts::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("점검 모드", maintenance::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("서버 속도 확인", watch::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("플레이어 기록", records::flush), 600L, 600L);
        itemRules = new ItemRules(this);
        listen(itemRules);
        hours = new ServerHours(this);
        listen(hours);
        backups = new BackupService(this);
        familyRestore = new FamilyRestore(this);
        rules = new RuleService(this);

        Scheduler.runGlobalTimer(plugin, guarded("규칙", rules::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("서버 운영 시간", hours::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("자동 백업", backups::tick), 20L, 20L);
        worldSettings = new WorldSettingsListener(this);
        listen(worldSettings);
        worldSettings.applyToLoadedWorlds();
    }

    public void startAuth() {
        auth = new AuthService(this);
        familyService = new FamilyService(this, auth);
        familyService.load();
        votes = new VoteService(this);
        board = new FamilyBoard(this);
        Scheduler.runGlobalTimer(plugin, guarded("가문 투표", votes::tick), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("가문 현황판", board::tick), 20L, 20L);
        listen(new FamilyNetherListener(this));
        auth.start();
        listen(new AuthListener(this, auth));
        listen(new FamilyListener(this));
        listen(new DiscordAdvice(this));
    }

    public void startGame() {
        gameService = new GameService(this);
        Scheduler.runGlobalTimer(plugin, guarded("가문의 파멸", gameService::tickBare), 20L, 20L);
        Scheduler.runGlobalTimer(plugin, guarded("승리 조건", gameService.victory()::tick), 20L, 20L);
        listen(new GameListener(this));
        listen(new PauseListener(this));
        if (BedListener.supported()) listen(new BedListener(gameService));
    }

    public void startPylons() {
        pylonService = new PylonService(this);
        pylonMenus = new PylonMenus(this);
        listen(new PylonListener(this, pylonMenus));
        listen(pylonMenus.scout());
        storageAudit = new StorageAudit(this);
        listen(storageAudit);
        reloadPylonTask();
    }

    /** pylon.yml 의 검사 주기를 다시 적용합니다. */
    public void reloadPylonTask() {
        if (pylonService == null) return;
        pylonService.reload();
        if (pylonTask != null) pylonTask.cancel();
        long interval = Math.max(5L, plugin.getConfig().getLong("pylon.check-interval-ticks", 20L));
        pylonTask = Scheduler.runGlobalTimer(plugin, guarded("파일런", pylonService::tick), interval, interval);
    }

    /** 강화석과 마법가루 얻기(채굴, 낚시, 제작, 분해)와, 모루에서 이어지는 룬 */
    public void startMaterials() {
        materialService = new MaterialService(this);
        listen(materialService);
        listen(new ClickSounds(plugin));
        runeService = new RuneService(this);
        listen(runeService);
        runeCombat = new RuneCombat(this, runeService);
        listen(runeCombat);
        listen(runeCombat.statuses());
        listen(new RuneLoot(this, runeService));
        Scheduler.runGlobalTimer(plugin, guarded("룬", runeCombat::tick), 20L, 10L);
        Scheduler.runGlobalTimer(plugin, guarded("상태 아이콘", runeCombat.badges()::tick), 20L, 2L);
        hud = new Hud(this);
        listen(hud);
        Scheduler.runGlobalTimer(plugin, guarded("HUD", hud::tick), 20L, 2L);
        engraver = new RuneEngraver(this, runeService);
        altar = new RuneAltar(this, runeService);
        altar.engraver(engraver);
        engraver.altar(altar);
        dismantle = new DismantleGui(this, materialService);
        dismantle.register();
    }

    public void startAvatars() {
        avatarManager = new AvatarManager(this, auth);
        avatarManager.start();
        listen(new AvatarListener(avatarManager));
        listen(new AvatarMenuListener(avatarManager));
    }

    public void startStatEngine() {
        listen(new ProjectileTagListener(enhance));
        listen(new JoinListener(this));
        statTicker = new StatTicker(plugin, enhance);
        listen(statTicker);
        reloadStatTicker();
    }

    public void startEndNether() {
        endAccess = new EndAccess(this);
        endListener = new EndListener(this, endAccess);
        dragonSkills = new DragonSkills(this);
        netherListener = new NetherListener(this);
        listen(endListener);
        listen(new DragonListener(this, endAccess));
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
        if (endAccess != null && endListener != null && dragonSkills != null) {
            Runnable accessTick = guarded("엔드 접근", endAccess::tick);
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
        plugin.reloadConfig();
        configs.loadMain(plugin.getConfig());
        if (rules != null) rules.changed();
    }

    public void reloadWorldSettings() {
        if (worldSettings != null) worldSettings.applyToLoadedWorlds();
    }

    /** world.yml 의 end-messages 항목을 보냅니다. 비어 있으면 보내지 않습니다. */
    public void send(CommandSender to, String key, Var... resolvers) {
        String body = plugin.getConfig().getString("end-messages." + key, "");
        if (body.isBlank()) return;
        String prefix = plugin.getConfig().getString("end-messages.prefix", "");
        TextUtil.send(to, Mini.mm(prefix + body, resolvers));
    }

    // ------------------------------------------------------------ 종료
    /** 애드온이 꺼지면 그 애드온이 등록한 효과, 룬 효과, 비용 종류, lore 요소를 해제합니다. */
    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) return;
        enhance.unregisterAll(event.getPlugin());
        pylons.unregisterAll(event.getPlugin());
        runes.unregisterAll(event.getPlugin());
    }

    /** 모든 모듈을 정리합니다. 한 단계가 실패해도 나머지는 계속합니다. */
    public void shutdown() {
        safely("반복 작업", this::stopTasks);
        safely("능력치 검사 작업", () -> { if (statTask != null) statTask.cancel(); });
        safely("파일런 메뉴", () -> { if (pylonMenus != null) pylonMenus.shutdown(); });
        safely("파일런", () -> {
            if (pylonTask != null) pylonTask.cancel();
            if (pylonService != null) pylonService.shutdown();
        });
        safely("재료 조합법", () -> { if (materialService != null) materialService.shutdown(); });
        safely("룬 효과", runes::shutdown);
        safely("룬", () -> { if (runeCombat != null) runeCombat.shutdown(); });
        safely("HUD", () -> { if (hud != null) hud.shutdown(); });
        safely("이름표 패킷", () -> nameTagPackets.unregister(plugin));
        safely("게임룰", () -> { if (gameRules != null) gameRules.stop(); });
        safely("아바타", () -> { if (avatarManager != null) avatarManager.shutdown(); });
        safely("디스코드 인증", () -> { if (auth != null) auth.shutdown(); });
        safely("능력치 검사", () -> { if (statTicker != null) statTicker.shutdown(); });
        safely("강화 API", enhance::shutdown);
        safely("비용 종류", costs::clear);
        safely("플레이어 기록", () -> { if (records != null) records.shutdown(); });
        safely("서버 감시", () -> { if (watch != null) watch.stop(); });
    }

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().log(Level.WARNING, "종료 정리 실패 (" + what + ")", e);
        }
    }
}
