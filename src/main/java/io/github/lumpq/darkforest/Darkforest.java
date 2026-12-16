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
import io.github.lumpq.darkforest.enchant.api.EnchantApi;
import io.github.lumpq.darkforest.enchant.engine.EnchantGuardListener;
import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceCommand;
import io.github.lumpq.darkforest.force.ForceGui;
import io.github.lumpq.darkforest.force.api.AttributeStat;
import io.github.lumpq.darkforest.force.api.ForceApi;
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
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class Darkforest extends JavaPlugin {
    private StatTicker ticker;
    private BukkitTask endTask;
    private BukkitTask netherTask;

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
        darkforest = this;
        Common.init(this);     // 강화/랜덤 인챈트 공용 도구

        saveDefaultConfig();      // config.yml (registry 포함)
        LegacyFiles.migrate(this);   // force/costs.yml, force/details/** 를 새 위치로 이동
        Force.init(this);      // common.yml, force/force.yml, force/items.yml
        ForceApi.init(this);
        registerBuiltins();
        Pack.init(this);       // pack.yml, pack/
        EnchantApi.init(this);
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
        getServer().getScheduler().runTaskTimer(this, ticker, 1L, Force.config().statTickInterval());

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

        getServer().getScheduler().runTask(this, () -> Force.reloadCosts(true));

        startTasks();

        // 외부 플러그인이 비용 종류/효과를 등록한 뒤(서버 시작 완료 후) costs.yml 을 한 번 더 읽어 경고를 확인
        getServer().getScheduler().runTask(this, () -> Force.reloadCosts(true));

        getLogger().info("능력치 " + ForceApi.stats().size() + "개, 특수 능력 " + ForceApi.skills().size() + "개, 비용 종류 " + ForceApi.costTypes().size() + "개 등록");
    }

    @Override
    public void onDisable() {
        stopTasks();
        if (avatars != null) avatars.shutdown();
        if (auth != null) auth.shutdown();
        if (ticker != null) ticker.shutdown();
        ForceApi.shutdown();
        Pack.shutdown();
    }

    private void registerBuiltins() {
        // 강화 비용 종류 - 세부 설정은 costs.yml, 사용 여부는 config.yml registry.costs
        ForceApi.registerCostType(new ItemCostType(this));
        ForceApi.registerCostType(new ExpCostType(this, ExpCostType.Unit.LEVEL));
        ForceApi.registerCostType(new ExpCostType(this, ExpCostType.Unit.POINTS));
        ForceApi.registerCostType(new FoodCostType(this));
        ForceApi.registerCostType(new HealthCostType(this));
        ForceApi.registerCostType(new MoneyCostType(this));

        // 능력치 (id, 기본 attribute, 기본 단위) - 세부 설정은 force/attributes/<id>.yml
        ForceApi.registerStat(new AttributeStat(this, "attack-speed", "attack_speed", AttributeStat.Mode.PERCENT));
        ForceApi.registerStat(new DamageStat(this));
        ForceApi.registerStat(new AttributeStat(this, "mining-efficiency", "block_break_speed", AttributeStat.Mode.PERCENT));
        ForceApi.registerStat(new ProjectileCountStat(this));
        ForceApi.registerStat(new AttributeStat(this, "max-health", "max_health", AttributeStat.Mode.FLAT));
        ForceApi.registerStat(new AttributeStat(this, "armor", "armor", AttributeStat.Mode.FLAT));
        ForceApi.registerStat(new AttributeStat(this, "move-speed", "movement_speed", AttributeStat.Mode.PERCENT));

        // 특수 능력 - 세부 설정은 force/skills/<id>.yml
        ForceApi.registerSkill(new IgnoreInvulnerabilitySkill(this));
        ForceApi.registerSkill(new ShieldSkill(this, "shield-delete", ShieldSkill.Action.DELETE));
        ForceApi.registerSkill(new ShieldSkill(this, "shield-break", ShieldSkill.Action.BREAK));
        ForceApi.registerSkill(new ArmorIgnoreSkill(this));
        ForceApi.registerSkill(new StunSkill(this));
        ForceApi.registerSkill(new DoubleDropSkill(this));
        ForceApi.registerSkill(new AutoPickupSkill(this));
        ForceApi.registerSkill(new ThunderStrikeSkill(this));
        ForceApi.registerSkill(new DamageImmunitySkill(this));
        ForceApi.registerSkill(new DamageReductionSkill(this));
        ForceApi.registerSkill(new ThornsSkill(this));
        ForceApi.registerSkill(new DoubleJumpSkill(this));
        ForceApi.registerSkill(new UnbreakableSkill(this));
        ForceApi.registerSkill(new LifeStealSkill(this));
    }

    /** 엔드/네더 반복 작업을 (다시) 시작합니다. StatTicker 등 다른 작업은 건드리지 않습니다. */
    public void startTasks() {
        stopTasks();
        var scheduler = getServer().getScheduler();
        // 1초마다: 엔드 폐쇄 판정 / 플레이어 퇴장·구역 제한 / 드래곤 스킬
        endTask = scheduler.runTaskTimer(this, () -> {
            access.tick();
            endListener.tick();
            skills.tick();
        }, 20L, 20L);
        long n = Math.max(1L, getConfig().getLong("nether-fire.check-interval-ticks", 20L));
        netherTask = scheduler.runTaskTimer(this, netherListener::tick, n, n);
    }

    private void stopTasks() {
        if (endTask != null) { endTask.cancel(); endTask = null; }
        if (netherTask != null) { netherTask.cancel(); netherTask = null; }
    }

    public void send(CommandSender to, String key, TagResolver... resolvers) {
        String body = getConfig().getString("messages." + key, "");
        if (body.isBlank()) return;
        String prefix = getConfig().getString("messages.prefix", "");
        to.sendMessage(MiniMessage.miniMessage().deserialize(prefix + body, resolvers));
    }
}
