package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.auth.AuthCommand;
import io.github.lumpq.darkforest.auth.AuthListener;
import io.github.lumpq.darkforest.auth.AuthService;
import io.github.lumpq.darkforest.avatar.AvatarListener;
import io.github.lumpq.darkforest.avatar.AvatarManager;
import io.github.lumpq.darkforest.avatar.AvatarMenuListener;
import io.github.lumpq.darkforest.command.DarkforestCommand;
import io.github.lumpq.darkforest.common.Common;
import io.github.lumpq.darkforest.common.LegacyFiles;
import io.github.lumpq.darkforest.common.cost.*;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.EnchantCommand;
import io.github.lumpq.darkforest.enchant.EnchantGui;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.enchant.engine.EnchantGuardListener;
import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceCommand;
import io.github.lumpq.darkforest.force.ForceGui;
import io.github.lumpq.darkforest.force.api.AttributeStat;
import io.github.lumpq.darkforest.force.api.ForceApiEngine;
import io.github.lumpq.darkforest.force.engine.JoinListener;
import io.github.lumpq.darkforest.force.engine.ProjectileTagListener;
import io.github.lumpq.darkforest.force.engine.StatTicker;
import io.github.lumpq.darkforest.force.skill.*;
import io.github.lumpq.darkforest.force.stat.DamageStat;
import io.github.lumpq.darkforest.force.stat.ProjectileCountStat;
import io.github.lumpq.darkforest.game.GameRuleModule;
import io.github.lumpq.darkforest.game.ender.*;
import io.github.lumpq.darkforest.game.nether.NetherListener;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.pack.PackCommand;
import io.github.lumpq.darkforest.pack.PackListener;
import io.github.lumpq.darkforest.platform.PlatformText;
import io.github.lumpq.darkforest.platform.PlatformScheduler;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class Darkforest extends JavaPlugin {
    private StatTicker ticker;
    private PlatformScheduler.TaskHandle endTask;
    private PlatformScheduler.TaskHandle netherTask;
    private PlatformScheduler.TaskHandle onlineNamesTask;

    public EndAccess access;
    public EndListener endListener;
    public NetherListener netherListener;
    public DragonSkills skills;
    public AuthService auth;
    public AvatarManager avatars;
    public GameRuleModule gameRules;
    public static Darkforest darkforest;

    @Override
    public void onEnable() {
        PlatformScheduler.initialize(this);
        PlatformScheduler.refreshOnlineNames();
        onlineNamesTask = PlatformScheduler.runGlobalTimer(this, PlatformScheduler::refreshOnlineNames, 1L, 20L);
        darkforest = this;
        Common.init(this);     // 강화/랜덤 인챈트 공용 도구

        saveDefaultConfig();      // config.yml (registry 포함)
        LegacyFiles.migrate(this);   // force/costs.yml, force/details/** 를 새 위치로 이동
        Force.init(this);      // common.yml, force/force.yml, force/items.yml
        ForceApiEngine.init(this);
        registerBuiltins();
        Pack.init(this);       // pack.yml, pack/
        EnchantApiEngine.init(this);
        Enchant.init(this);    // enchant/enchant.yml

        // 게임룰 적용/동기화 (config.yml gamerules)
        gameRules = new GameRuleModule(this);
        gameRules.start();

        var pm = getServer().getPluginManager();

        // 디스코드 인증 (config.yml auth)
        auth = new AuthService(this);
        auth.start();
        pm.registerEvents(new AuthListener(auth), this);

        // 접속 종료 아바타 (config.yml avatar). 인증 정보를 사용하므로 auth 다음에 시작
        avatars = new AvatarManager(this, auth);
        avatars.start();
        pm.registerEvents(new AvatarListener(avatars), this);
        pm.registerEvents(new AvatarMenuListener(avatars), this);

        pm.registerEvents(new ProjectileTagListener(), this);
        pm.registerEvents(new JoinListener(this), this);
        ticker = new StatTicker();
        pm.registerEvents(ticker, this);
        PlatformScheduler.runGlobalTimer(this, ticker, 1L, Force.config().statTickInterval());

        access = new EndAccess(this);
        endListener = new EndListener(this, access);
        skills = new DragonSkills(this);

        netherListener = new NetherListener(this);

        pm.registerEvents(endListener, this);
        pm.registerEvents(new DragonListener(this, access), this);
        pm.registerEvents(netherListener, this);

        ForceGui gui = new ForceGui(this);
        pm.registerEvents(gui, this);
        pm.registerEvents(new PackListener(this), this);

        EnchantGui enchantGui = new EnchantGui(this);
        pm.registerEvents(enchantGui, this);
        pm.registerEvents(new EnchantGuardListener(), this);

        // /darkforest <reload|force|pack|end|auth>
        ForceCommand forceCommand = new ForceCommand(gui);
        EnchantCommand enchantCommand = new EnchantCommand(enchantGui);
        EndCommand endCommand = new EndCommand(this);
        AuthCommand authCommand = new AuthCommand(this, auth);
        DarkforestCommand root = new DarkforestCommand(this,
                forceCommand,
                enchantCommand,
                new PackCommand(),
                endCommand,
                authCommand);
        PluginCommand df = getCommand("darkforest");
        if (df != null) {
            df.setExecutor(root);
            df.setTabCompleter(root);
        }

        PlatformScheduler.runGlobal(this, () -> Force.reloadCosts(true));

        startTasks();

        // 외부 플러그인이 비용 종류/효과를 등록한 뒤(서버 시작 완료 후) costs.yml 을 한 번 더 읽어 경고를 확인
        PlatformScheduler.runGlobal(this, () -> Force.reloadCosts(true));

        getLogger().info("능력치 " + ForceApiEngine.stats().size() + "개, 특수 능력 " + ForceApiEngine.skills().size() + "개, 비용 종류 " + ForceApiEngine.costTypes().size() + "개 등록");
    }

    @Override
    public void onDisable() {
        if (onlineNamesTask != null) onlineNamesTask.cancel();
        stopTasks();
        io.github.lumpq.darkforest.auth.NameTagPackets.unregister(this);
        if (avatars != null) avatars.shutdown();
        if (auth != null) auth.shutdown();
        if (ticker != null) ticker.shutdown();
        ForceApiEngine.shutdown();
        Pack.shutdown();
    }

    private void registerBuiltins() {
        // 강화 비용 종류 - 세부 설정은 costs.yml, 사용 여부는 config.yml registry.costs
        ForceApiEngine.registerCostType(new ItemCostType(this));
        ForceApiEngine.registerCostType(new ExpCostType(this, ExpCostType.Unit.LEVEL));
        ForceApiEngine.registerCostType(new ExpCostType(this, ExpCostType.Unit.POINTS));
        ForceApiEngine.registerCostType(new FoodCostType(this));
        ForceApiEngine.registerCostType(new HealthCostType(this));
        ForceApiEngine.registerCostType(new MoneyCostType(this));

        // 능력치 (id, 기본 attribute, 기본 단위) - 세부 설정은 force/attributes/<id>.yml
        ForceApiEngine.registerStat(new AttributeStat(this, "attack-speed", "attack_speed", AttributeStat.Mode.PERCENT));
        ForceApiEngine.registerStat(new DamageStat(this));
        ForceApiEngine.registerStat(new AttributeStat(this, "mining-efficiency", "block_break_speed", AttributeStat.Mode.PERCENT));
        ForceApiEngine.registerStat(new ProjectileCountStat(this));
        ForceApiEngine.registerStat(new AttributeStat(this, "max-health", "max_health", AttributeStat.Mode.FLAT));
        ForceApiEngine.registerStat(new AttributeStat(this, "armor", "armor", AttributeStat.Mode.FLAT));
        ForceApiEngine.registerStat(new AttributeStat(this, "move-speed", "movement_speed", AttributeStat.Mode.PERCENT));

        // 특수 능력 - 세부 설정은 force/skills/<id>.yml
        ForceApiEngine.registerSkill(new IgnoreInvulnerabilitySkill(this));
        ForceApiEngine.registerSkill(new ShieldSkill(this, "shield-delete", ShieldSkill.Action.DELETE));
        ForceApiEngine.registerSkill(new ShieldSkill(this, "shield-break", ShieldSkill.Action.BREAK));
        ForceApiEngine.registerSkill(new ArmorIgnoreSkill(this));
        ForceApiEngine.registerSkill(new StunSkill(this));
        ForceApiEngine.registerSkill(new DoubleDropSkill(this));
        ForceApiEngine.registerSkill(new AutoPickupSkill(this));
        ForceApiEngine.registerSkill(new ThunderStrikeSkill(this));
        ForceApiEngine.registerSkill(new DamageImmunitySkill(this));
        ForceApiEngine.registerSkill(new DamageReductionSkill(this));
        ForceApiEngine.registerSkill(new ThornsSkill(this));
        ForceApiEngine.registerSkill(new DoubleJumpSkill(this));
        ForceApiEngine.registerSkill(new UnbreakableSkill(this));
        ForceApiEngine.registerSkill(new LifeStealSkill(this));
    }

    /** 엔드/네더 반복 작업을 (다시) 시작합니다. StatTicker 등 다른 작업은 건드리지 않습니다. */
    public void startTasks() {
        stopTasks();
        // 1초마다: 엔드 폐쇄 판정 / 플레이어 퇴장·구역 제한 / 드래곤 스킬
        endTask = PlatformScheduler.runGlobalTimer(this, () -> {
            access.tick();
            endListener.tick();
            skills.tick();
        }, 20L, 20L);
        long n = Math.max(1L, getConfig().getLong("nether-fire.check-interval-ticks", 20L));
        netherTask = PlatformScheduler.runGlobalTimer(this, netherListener::tick, n, n);
    }

    private void stopTasks() {
        if (endTask != null) { endTask.cancel(); endTask = null; }
        if (netherTask != null) { netherTask.cancel(); netherTask = null; }
    }

    public void send(CommandSender to, String key, TagResolver... resolvers) {
        String body = getConfig().getString("messages." + key, "");
        if (body.isBlank()) return;
        String prefix = getConfig().getString("messages.prefix", "");
        PlatformText.send(to, MiniMessage.miniMessage().deserialize(prefix + body, resolvers));
    }
}
