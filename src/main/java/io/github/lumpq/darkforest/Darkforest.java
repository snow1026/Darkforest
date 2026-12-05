package io.github.lumpq.darkforest;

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
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class Darkforest extends JavaPlugin {
    private StatTicker ticker;

    @Override
    public void onEnable() {
        saveDefaultConfig();   // config.yml (registry 포함)
        Force.init(this);      // force/force.yml, force/items.yml
        ForceApi.init(this);
        registerBuiltins();

        getServer().getPluginManager().registerEvents(new ProjectileTagListener(), this);
        getServer().getPluginManager().registerEvents(new JoinListener(this), this);
        ticker = new StatTicker();
        getServer().getScheduler().runTaskTimer(this, ticker, 1L, Force.config().statTickInterval());

        ForceGui gui = new ForceGui(this);
        getServer().getPluginManager().registerEvents(gui, this);
        ForceCommand command = new ForceCommand(this, gui);
        PluginCommand df = getCommand("darkforest");
        if (df != null) {
            df.setExecutor(command);
            df.setTabCompleter(command);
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
}
