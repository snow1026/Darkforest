package io.github.lumpq.darkforest.bootstrap;

import io.github.lumpq.darkforest.DarkforestProvider;
import io.github.lumpq.darkforest.bootstrap.StartupReport.Outcome;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthCommand;
import io.github.lumpq.darkforest.core.auth.AuthSettings;
import io.github.lumpq.darkforest.core.command.DarkforestCommand;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.enchant.EnchantCommand;
import io.github.lumpq.darkforest.core.enchant.EnchantGui;
import io.github.lumpq.darkforest.core.enchant.engine.EnchantGuardListener;
import io.github.lumpq.darkforest.core.enhance.EnhanceCommand;
import io.github.lumpq.darkforest.core.enhance.EnhanceGui;
import io.github.lumpq.darkforest.core.family.FamilyCommand;
import io.github.lumpq.darkforest.core.game.ender.EndCommand;
import io.github.lumpq.darkforest.core.game.world.WorldSettings;
import io.github.lumpq.darkforest.core.pack.PackCommand;
import io.github.lumpq.darkforest.core.pack.PackConfig;
import io.github.lumpq.darkforest.core.pack.PackListener;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.snow.SnowSupport;
import io.github.lumpq.darkforest.core.version.MinecraftVersion;
import io.github.lumpq.darkforest.core.version.VersionLoader;
import io.github.lumpq.darkforest.cost.CostType;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 서버 버전에 맞는 구현을 고르고 기능 모듈을 하나씩 시작합니다.
 * 한 모듈이 실패해도 나머지는 계속 시작하며, 결과는 {@link StartupReport}에 남습니다.
 */
public final class DarkforestBootstrap {
    private final JavaPlugin plugin;
    private DarkforestImpl darkforest;
    private StartupReport report;
    private boolean enhanceReady;
    private boolean enchantReady;

    public DarkforestBootstrap(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        report = new StartupReport(plugin);
        if (!report.run("버전 모듈", this::loadVersion) || !report.run("설정 파일", this::loadConfigs)) {
            report.print(true);
            plugin.getServer().getPluginManager().disablePlugin(plugin);
            return;
        }

        enhanceReady = report.run("강화", this::startEnhance);
        report.run("리소스팩", this::startPack);
        enchantReady = report.run("랜덤 인챈트", this::startEnchant);
        report.run("게임룰 / 핑 표시", this::startGameRules);
        report.run("월드 경계 / 나침반", this::startWorldSettings);
        report.run("디스코드 인증", this::startAuth);
        report.run("접속 종료 아바타", this::startAvatars);
        report.run("능력치 검사 / 투사체", this::startStatEngine);
        report.run("엔드 / 네더", this::startEndNether);
        report.run("GUI / 명령어", this::startCommands);
        report.run("외부 연동", this::checkIntegrations);
        report.print(false);

        // 애드온이 비용 종류를 등록한 뒤(모든 플러그인이 켜진 첫 틱)에 costs.yml 을 한 번 더 검사
        Scheduler.runGlobal(plugin, this::checkAfterStart);
        // 디스코드 봇처럼 비동기로 시작하는 기능의 경고까지 모은 뒤 수집을 끝냄
        Scheduler.runGlobalLater(plugin, () -> {
            boolean offline = darkforest.auth() != null && darkforest.auth().botDisconnected();
            report.followUp("시작 10초 후", List.of(), offline
                    ? List.of("디스코드 봇이 아직 연결되지 않았습니다 (토큰, guild-id, Message Content Intent 확인)") : List.of());
            report.close();
        }, 200L);
    }

    public void disable() {
        if (darkforest != null) darkforest.shutdown();
        DarkforestProvider.set(null);
        if (report != null) report.close();
    }

    // ------------------------------------------------------------ 모듈
    private Outcome loadVersion() {
        MinecraftVersion version = MinecraftVersion.current();
        darkforest = new DarkforestImpl(plugin, VersionLoader.load(version, plugin.getLogger()));
        DarkforestProvider.set(darkforest);
        listen(darkforest);
        return Outcome.ok("Minecraft " + version + ", 모듈 " + darkforest.bridge().id());
    }

    private Outcome loadConfigs() {
        plugin.saveDefaultConfig();
        darkforest.reloadManagedConfig();
        return Outcome.ok("plugins/" + plugin.getName(),
                config().getBoolean("debug", false) ? new String[]{"debug: true. 상세 로그가 출력됩니다"} : new String[0]);
    }

    private Outcome startEnhance() {
        darkforest.enhanceEngine().init();
        BuiltinEffects.register(darkforest);
        darkforest.enhance().refreshActive();
        if (!darkforest.enhance().isActive()) return Outcome.off("config.yml enhance.enabled=false");

        List<String> lines = new ArrayList<>();
        String stats = inspect("능력치", "stats", darkforest.enhance().stats(), lines);
        String skills = inspect("특수 능력", "skills", darkforest.enhance().skills(), lines);
        boolean warn = lines.stream().anyMatch(line -> line.contains("대상 없음"));
        Collection<CostType> costs = darkforest.costs().all();
        long costsOn = costs.stream().filter(darkforest.costs()::isEnabled).count();
        return Outcome.of(warn, "능력치 " + stats + ", 특수 능력 " + skills + ", 비용 " + costsOn + "/" + costs.size()
                + ", 최대 " + darkforest.enhance().maxLevel() + "강", lines);
    }

    private Outcome startPack() {
        darkforest.pack().init(plugin);
        if (!darkforest.pack().enabled()) return Outcome.off("pack.yml enabled=false");

        PackConfig config = darkforest.pack().config();
        List<String> lines = new ArrayList<>();
        boolean warn = false;
        if (config.buildOnStart) {
            lines.add("빌드: 백그라운드에서 진행 중");
        }
        lines.add("호스팅: " + (config.host.enabled() ? config.host.bind() + ":" + config.host.port() : "꺼짐")
                + ", 자동 전송: " + onOff(config.send.enabled()));
        if (config.send.enabled() && blank(config.send.url()) && (!config.host.enabled() || blank(config.host.publicUrl()))) {
            warn = true;
            lines.add("자동 전송이 켜져 있지만 send.url 과 host.public-url 이 모두 없어 플레이어가 받지 못할 수 있습니다");
        }
        return Outcome.of(warn, "pack.yml 활성", lines);
    }

    private Outcome startEnchant() {
        darkforest.enchantEngine().init();
        darkforest.enchant().refreshActive();
        if (!darkforest.enchant().isActive()) {
            return Outcome.off("config.yml enchant.enabled=false. 바닐라 인챈트 테이블이 동작합니다");
        }
        return Outcome.ok("최대 슬롯 " + darkforest.enchant().maxCapacity() + "개");
    }

    private Outcome startGameRules() {
        darkforest.startGameRules();
        String ping = "탭 핑 표시: " + onOff(config().getBoolean("gamerules.ping-display.enabled", true));
        return config().getBoolean("gamerules.enabled", true)
                ? Outcome.ok("게임룰 동기화 켜짐", ping) : Outcome.off("gamerules.yml gamerules.enabled=false", ping);
    }

    private Outcome startWorldSettings() {
        darkforest.startWorldSettings();
        WorldSettings settings = WorldSettings.from(config());
        return Outcome.ok("월드 크기 " + (long) settings.borderSize() + ", 중심 " + settings.borderCenterX() + ", " + settings.borderCenterZ());
    }

    private Outcome startAuth() {
        darkforest.startAuth();
        AuthSettings settings = darkforest.auth().settings();
        if (!settings.enabled()) return Outcome.off("auth.yml auth.enabled=false. 누구나 접속할 수 있습니다");

        List<String> lines = new ArrayList<>();
        boolean warn = false;
        int users = darkforest.auth().store().all().size();
        lines.add("등록된 사용자 " + users + "명, OP 우회 " + onOff(settings.bypassOps()));
        if (users == 0 && !settings.bypassOps()) {
            warn = true;
            lines.add("지금은 아무도 접속할 수 없습니다 (콘솔: darkforest auth register <마크닉네임> <userName>)");
        }
        if (settings.token().isEmpty() || settings.guildId().isEmpty()) {
            warn = true;
            lines.add("디스코드 봇 꺼짐: auth.discord.token / guild-id 가 비어 있습니다");
        } else {
            lines.add("디스코드 봇: 비동기로 시작 중");
        }
        return Outcome.of(warn, "auth.enabled=true", lines);
    }

    private Outcome startAvatars() {
        if (darkforest.auth() == null) return Outcome.skip("디스코드 인증 모듈이 시작되지 않음");
        darkforest.startAvatars();
        if (!config().getBoolean("avatar.enabled", true)) {
            return Outcome.off("avatar.yml avatar.enabled=false. 남은 데이터는 접속할 때 복구합니다");
        }
        return Outcome.ok("등록자만 생성: " + (config().getBoolean("avatar.registered-only", true) ? "예" : "아니오"));
    }

    private Outcome startStatEngine() {
        if (!enhanceReady) return Outcome.skip("강화 모듈이 시작되지 않음");
        darkforest.startStatEngine();
        return Outcome.ok("장비 검사 " + darkforest.enhanceEngine().config().statTickInterval() + "틱 주기");
    }

    private Outcome startEndNether() {
        darkforest.startEndNether();
        List<String> lines = new ArrayList<>();
        boolean warn = false;
        if (config().getBoolean("end-access.enabled", true)) {
            lines.add("엔드 개방 스케줄: 현재 " + darkforest.access().state() + ", 다음 개방 " + darkforest.access().nextOpeningText());
            String zone = config().getString("end-access.timezone", "UTC");
            try {
                ZoneId.of(zone);
            } catch (DateTimeException e) {
                warn = true;
                lines.add("end-access.timezone 값이 올바르지 않습니다: \"" + zone + "\" (예: Asia/Seoul)");
            }
        }
        lines.add("드래곤 처치 후 엔드 폐쇄 " + onOff(config().getBoolean("end-close.enabled", true))
                + ", 네더 화염 " + onOff(config().getBoolean("nether-fire.enabled", true))
                + ", 워든 드롭 " + onOff(config().getBoolean("warden-drop.enabled", true)));
        return Outcome.of(warn, "규칙 적용", lines);
    }

    private Outcome startCommands() {
        PluginCommand command = plugin.getCommand("darkforest");
        if (command == null) throw new IllegalStateException("plugin.yml 에 darkforest 명령어가 없습니다");
        // 아래에서 실패하더라도 /darkforest status 는 쓸 수 있도록 먼저 등록
        install(command, null);

        listen(new PackListener(darkforest));
        SettingsCommand settings = new SettingsCommand(darkforest);
        EnhanceCommand enhance = null;
        EnchantCommand enchant = null;
        // GUI 는 명령어와 별개로 모듈마다 연결 (다른 모듈이 실패해도 모루와 인챈트 테이블은 동작)
        if (enhanceReady) {
            EnhanceGui gui = new EnhanceGui(darkforest);
            listen(gui);
            enhance = new EnhanceCommand(gui, settings, darkforest.enhanceEngine());
        }
        if (enchantReady) {
            EnchantGui gui = new EnchantGui(darkforest.pack(), darkforest.common(), darkforest.enchantEngine(), darkforest.enchant());
            listen(gui);
            listen(new EnchantGuardListener(darkforest.enchantEngine(), darkforest.enchant()));
            enchant = new EnchantCommand(gui, settings, darkforest.enchantEngine(), darkforest.enchant());
        }
        if (enhance == null || enchant == null || darkforest.families() == null || darkforest.access() == null) {
            return Outcome.warn("일부 모듈이 시작되지 않아 명령어는 /darkforest status 만 사용할 수 있습니다");
        }
        install(command, new DarkforestCommand(darkforest, enhance, enchant,
                new PackCommand(darkforest.pack(), settings),
                new EndCommand(darkforest, settings),
                new AuthCommand(darkforest, darkforest.auth()),
                new FamilyCommand(darkforest, darkforest.families())));
        return Outcome.ok("/darkforest 등록");
    }

    private void install(PluginCommand command, DarkforestCommand root) {
        RootCommand executor = new RootCommand(report, root);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private Outcome checkIntegrations() {
        String snow = SnowSupport.available(plugin)
                ? "SnowLibrary " + version("SnowLibrary") + ": 스케줄러와 공용 설정에 사용" : "SnowLibrary 없음: 내장 구현 사용";
        if (plugin.getServer().getPluginManager().getPlugin("Vault") != null) {
            return Outcome.ok("Vault " + version("Vault") + " 감지", snow);
        }
        CostType money = darkforest.costs().get("money");
        return money != null && darkforest.costs().isEnabled(money)
                ? Outcome.warn("Vault 없음. money 비용은 지불할 수 없습니다", snow) : Outcome.off("Vault 없음", snow);
    }

    // ------------------------------------------------------------ 시작 후 점검
    private void checkAfterStart() {
        List<String> addons = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (enhanceReady) {
            darkforest.enhanceEngine().reloadCosts(true);
            darkforest.enhance().stats().forEach(stat -> addExternal(addons, "능력치", stat.id(), stat.owner()));
            darkforest.enhance().skills().forEach(skill -> addExternal(addons, "특수 능력", skill.id(), skill.owner()));
            darkforest.costs().all().forEach(type -> addExternal(addons, "비용 종류", type.id(), type.owner()));
            CostType money = darkforest.costs().get("money");
            if (money != null && darkforest.costs().isEnabled(money) && vaultWithoutEconomy()) {
                warnings.add("Vault 는 있지만 경제 플러그인이 없어 money 비용이 동작하지 않습니다");
            }
        }
        report.followUp("서버 시작 직후", addons, warnings);
    }

    private void addExternal(List<String> out, String kind, String id, Plugin owner) {
        if (owner != plugin) out.add("애드온 " + kind + " " + id + " (" + owner.getName() + ")");
    }

    private boolean vaultWithoutEconomy() {
        if (plugin.getServer().getPluginManager().getPlugin("Vault") == null) return false;
        try {
            return Bukkit.getServicesManager().getRegistration(Class.forName("net.milkbowl.vault.economy.Economy")) == null;
        } catch (ClassNotFoundException | LinkageError e) {
            return true;
        }
    }

    /** @return "켜진 수/전체 수". 꺼졌거나 대상이 없는 효과는 lines 에 추가 */
    private static String inspect(String label, String section, Collection<? extends EnhanceEffect> effects, List<String> lines) {
        int on = 0;
        for (EnhanceEffect effect : effects) {
            if (!effect.enabled()) {
                lines.add(label + " 비활성: " + effect.id() + " (registry.yml registry." + section + "." + effect.id() + ")");
                continue;
            }
            on++;
            if (effect.groups().isEmpty()) {
                lines.add(label + " 대상 없음: " + effect.id() + " (enhance/" + effect.folder() + "/" + effect.id() + ".yml 의 targets 확인)");
            }
        }
        return on + "/" + effects.size();
    }

    @SuppressWarnings("DataFlowIssue") // 설치된 플러그인만 전달함
    private String version(String name) {
        return plugin.getServer().getPluginManager().getPlugin(name).getPluginMeta().getVersion();
    }

    private void listen(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    private FileConfiguration config() { return plugin.getConfig(); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String onOff(boolean value) { return value ? "켜짐" : "꺼짐"; }
}
