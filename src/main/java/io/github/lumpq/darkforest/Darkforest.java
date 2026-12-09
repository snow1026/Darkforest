package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.command.DarkforestCommand;
import io.github.lumpq.darkforest.force.Force;
import io.github.lumpq.darkforest.force.ForceCommand;
import io.github.lumpq.darkforest.force.ForceGui;
import io.github.lumpq.darkforest.force.api.AttributeStat;
import io.github.lumpq.darkforest.force.api.ForceApi;
import io.github.lumpq.darkforest.force.cost.*;
import io.github.lumpq.darkforest.force.engine.JoinListener;
import io.github.lumpq.darkforest.force.engine.ProjectileTagListener;
import io.github.lumpq.darkforest.force.engine.StatTicker;
import io.github.lumpq.darkforest.force.skill.*;
import io.github.lumpq.darkforest.force.stat.DamageStat;
import io.github.lumpq.darkforest.force.stat.ProjectileCountStat;
import io.github.lumpq.darkforest.game.ender.DragonListener;
import io.github.lumpq.darkforest.game.ender.DragonSkills;
import io.github.lumpq.darkforest.game.ender.EndAccess;
import io.github.lumpq.darkforest.game.ender.EndListener;
import io.github.lumpq.darkforest.game.nether.NetherListener;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class Darkforest extends JavaPlugin {
    private StatTicker ticker;
    public EndAccess access;
    public EndListener endListener;
    public NetherListener netherListener;
    public DragonSkills skills;
    public static Darkforest darkforest;

    @Override
    public void onEnable() {
        darkforest = this;

        saveDefaultConfig();   // config.yml (registry 포함)
        Force.init(this);      // force/force.yml, force/items.yml
        ForceApi.init(this);
        registerBuiltins();

        var pm = getServer().getPluginManager();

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
        ForceCommand command = new ForceCommand(this, gui);
        PluginCommand df = getCommand("darkforest");
        if (df != null) {
            df.setExecutor(command);
            df.setTabCompleter(command);
        }

        DarkforestCommand gmCommand = new DarkforestCommand(this);
        PluginCommand gm = getCommand("ender");
        if (gm != null) {
            gm.setExecutor(gmCommand);
        }

        // 외부 플러그인이 비용 종류/효과를 등록한 뒤(서버 시작 완료 후) costs.yml 을 한 번 더 읽어 경고를 확인
        getServer().getScheduler().runTask(this, () -> Force.reloadCosts(true));

        getLogger().info("능력치 " + ForceApi.stats().size() + "개, 특수 능력 " + ForceApi.skills().size()
                + "개, 비용 종류 " + ForceApi.costTypes().size() + "개 등록");
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.shutdown();
        ForceApi.shutdown();
    }

    private void registerBuiltins() {
        // 강화 비용 종류 - 세부 설정은 force/costs.yml, 사용 여부는 config.yml registry.costs
        ForceApi.registerCostType(new ItemCostType(this));
        ForceApi.registerCostType(new ExpCostType(this, ExpCostType.Unit.LEVEL));
        ForceApi.registerCostType(new ExpCostType(this, ExpCostType.Unit.POINTS));
        ForceApi.registerCostType(new FoodCostType(this));
        ForceApi.registerCostType(new HealthCostType(this));
        ForceApi.registerCostType(new MoneyCostType(this));

        // 능력치 (id, 기본 attribute, 기본 단위) - 세부 설정은 force/details/<id>.yml
        ForceApi.registerStat(new AttributeStat(this, "attack-speed", "attack_speed", AttributeStat.Mode.PERCENT));
        ForceApi.registerStat(new DamageStat(this));
        ForceApi.registerStat(new AttributeStat(this, "mining-efficiency", "block_break_speed", AttributeStat.Mode.PERCENT));
        ForceApi.registerStat(new ProjectileCountStat(this));
        ForceApi.registerStat(new AttributeStat(this, "max-health", "max_health", AttributeStat.Mode.FLAT));
        ForceApi.registerStat(new AttributeStat(this, "armor", "armor", AttributeStat.Mode.FLAT));
        ForceApi.registerStat(new AttributeStat(this, "move-speed", "movement_speed", AttributeStat.Mode.PERCENT));

        // 특수 능력 - 세부 설정은 force/details/skills/<id>.yml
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

    public void startTasks() {
        var scheduler = getServer().getScheduler();
        scheduler.cancelTasks(this);
        // 1초마다: 엔드 폐쇄 판정 / 플레이어 퇴장·구역 제한 / 드래곤 스킬
        scheduler.runTaskTimer(this, () -> {
            access.tick();
            endListener.tick();
            skills.tick();
        }, 20L, 20L);
        long n = Math.max(1L, getConfig().getLong("nether-fire.check-interval-ticks", 20L));
        scheduler.runTaskTimer(this, netherListener::tick, n, n);
    }

    public void send(CommandSender to, String key, TagResolver... resolvers) {
        String body = getConfig().getString("messages." + key, "");
        if (body.isBlank()) return;
        String prefix = getConfig().getString("messages.prefix", "");
        to.sendMessage(MiniMessage.miniMessage().deserialize(prefix + body, resolvers));
    }
}
