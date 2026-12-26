package io.github.lumpq.darkforest.bootstrap;

import io.github.lumpq.darkforest.DarkforestProvider;
import io.github.lumpq.darkforest.bootstrap.StartupReport.Outcome;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthSettings;
import io.github.lumpq.darkforest.core.auth.DiscordAdvice;
import io.github.lumpq.darkforest.core.common.UpdateChecker;
import io.github.lumpq.darkforest.core.backup.BackupService;
import io.github.lumpq.darkforest.core.command.DarkforestCommand;
import io.github.lumpq.darkforest.core.enchant.EnchantGui;
import io.github.lumpq.darkforest.core.enchant.engine.EnchantGuardListener;
import io.github.lumpq.darkforest.core.enhance.EnhanceGui;
import io.github.lumpq.darkforest.core.game.world.WorldSettings;
import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.platform.PlatformLoader;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.snow.SnowHooks;
import io.github.lumpq.darkforest.core.version.VersionBridge;
import io.github.lumpq.darkforest.core.version.VersionLoader;
import io.github.lumpq.darkforest.cost.CostType;
import io.github.lumpq.darkforest.enhance.EnhanceEffect;
import io.github.lumpq.snowlib.MinecraftVersion;
import io.github.lumpq.snowlib.Platform;
import io.github.lumpq.snowlib.Snow;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 서버 플랫폼과 버전에 맞는 구현을 고르고 기능 모듈을 하나씩 시작합니다.
 * 한 모듈이 실패해도 나머지는 계속 시작하며, 결과는 {@link StartupReport}에 남습니다.
 */
public final class DarkforestBootstrap {
    private static final MinecraftVersion MINIMUM = MinecraftVersion.parse("1.21.9");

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
        if (!report.run("플랫폼", this::loadPlatform) || !report.run("설정 파일", this::loadConfigs)) {
            report.print(true);
            plugin.getServer().getPluginManager().disablePlugin(plugin);
            return;
        }

        enhanceReady = report.run("강화", this::startEnhance);
        report.run("텍스처", this::startTextures);
        enchantReady = report.run("랜덤 인챈트", this::startEnchant);
        report.run("게임룰 / 핑 표시", this::startGameRules);
        report.run("월드 경계 / 나침반", this::startWorldSettings);
        report.run("디스코드 인증", this::startAuth);
        report.run("가문", this::startFamily);
        report.run("팀 게임", this::startGame);
        report.run("파일런", this::startPylons);
        report.run("재료 얻기 / 룬", this::startMaterials);
        report.run("접속 종료 아바타", this::startAvatars);
        report.run("능력치 검사 / 투사체", this::startStatEngine);
        report.run("엔드 / 네더", this::startEndNether);
        report.run("SnowLib 연동", this::startSnow);
        report.run("GUI / 명령어", this::startCommands);
        report.run("외부 연동", this::checkIntegrations);
        report.print(false);
        if (config().getBoolean("update-check.enabled", true)) new UpdateChecker(plugin, UpdateChecker.RELEASES, plugin.getDescription().getVersion()).start();

        // 애드온이 비용 종류를 등록한 뒤(모든 플러그인이 켜진 첫 틱)에 items.yml 을 한 번 더 검사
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
    private Outcome loadPlatform() {
        Platform type = Snow.get().platform();
        MinecraftVersion version = Snow.get().version();
        if (!version.isAtLeast(MINIMUM)) throw new IllegalStateException("Minecraft " + MINIMUM + " 이상이 필요합니다. 현재 " + version);
        PlatformBridge platform = PlatformLoader.load(type);
        // 이름표 패킷 모듈은 Mojang 이름을 쓰는 Paper 계열 서버용
        VersionBridge bridge = VersionLoader.load(version, type != Platform.SPIGOT, plugin.getLogger());
        darkforest = new DarkforestImpl(plugin, platform, bridge);
        DarkforestProvider.set(darkforest);
        listen(darkforest);
        return Outcome.ok(platform.name() + ", Minecraft " + version + ", 이름표 모듈 " + (bridge.nameTags() == null ? "없음" : bridge.id()));
    }

    private Outcome loadConfigs() {
        BackupService.restoreScheduled(plugin);
        try {
            darkforest.configs().migrate();
        } catch (IOException e) {
            throw new IllegalStateException("예전 설정 파일을 옮기지 못했습니다.", e);
        }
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

    private Outcome startTextures() {
        darkforest.textures().register();
        listen(darkforest.textures());
        if (!config().getBoolean("textures.enabled", true)) return Outcome.off("config.yml textures.enabled=false");
        if (!darkforest.textures().enabled()) return Outcome.off("SnowLibrary 리소스팩이 꺼져 있어 바닐라 아이템으로 표시합니다");
        return Outcome.ok("텍스처 " + darkforest.textures().count() + "개를 SnowLibrary 서버 팩에 등록");
    }

    private Outcome startSnow() {
        SnowHooks.register(darkforest);
        return Outcome.ok("SnowLibrary " + version("SnowLibrary"), "placeholder: <darkforest_level>, <darkforest_family>, <darkforest_end>",
                "GUI action: darkforest_enhance, darkforest_enchant");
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
                ? Outcome.ok("게임룰 동기화 켜짐", ping) : Outcome.off("world.yml gamerules.enabled=false", ping);
    }

    private Outcome startWorldSettings() {
        darkforest.startWorldSettings();
        WorldSettings settings = WorldSettings.from(config());
        return Outcome.ok("월드 크기 " + (long) settings.borderSize() + ", 중심 " + settings.borderCenterX() + ", " + settings.borderCenterZ(), "운영 시간: " + darkforest.hours().status());
    }

    private Outcome startAuth() {
        darkforest.startAuth();
        AuthSettings settings = darkforest.auth().settings();
        boolean advice = DiscordAdvice.needed(darkforest);
        String recommend = "Discord 연동을 적극 권장합니다. 가문 대화와 알림, 규칙과 패치 안내에 사용합니다 (README의 Discord 봇 준비)";
        if (!settings.enabled()) return Outcome.off("players.yml auth.enabled=false. 누구나 접속할 수 있습니다", advice ? new String[]{recommend} : new String[0]);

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
            if (advice) lines.add(recommend);
        } else {
            lines.add("디스코드 봇: 비동기로 시작 중");
        }
        return Outcome.of(warn, "auth.enabled=true", lines);
    }

    private Outcome startFamily() {
        if (darkforest.familyService() == null) return Outcome.skip("인증 모듈이 시작되지 않음");
        if (!darkforest.familyService().enabled()) return Outcome.off("team.yml family.enabled=false");
        int families = darkforest.familyService().store().all().size();
        return Outcome.ok("가문 " + families + "개, " + (darkforest.familyService().linked() ? "인증과 Discord 연동" : "단독 사용 (마인크래프트 이름, Discord 연동 없음)"));
    }

    private Outcome startGame() {
        if (darkforest.familyService() == null) return Outcome.skip("가문 모듈이 시작되지 않음");
        darkforest.startGame();
        if (!config().getBoolean("game.enabled", true)) return Outcome.off("team.yml game.enabled=false");
        return Outcome.ok(darkforest.gameService().running() ? "진행 중" : "대기 중 (/darkforest start)",
                "채팅: " + config().getString("game.chat.mode", "blocked") + ", 사망 접속 제한 " + onOff(config().getBoolean("game.death-ban.enabled", true)));
    }

    private Outcome startPylons() {
        if (darkforest.gameService() == null) return Outcome.skip("팀 게임 모듈이 시작되지 않음");
        darkforest.startPylons();
        if (!config().getBoolean("pylon.enabled", true)) return Outcome.off("pylon.yml pylon.enabled=false");
        return Outcome.ok("파일런 " + darkforest.pylonService().all().size() + "개");
    }

    private Outcome startMaterials() {
        darkforest.startMaterials();
        return Outcome.ok("채굴 " + onOff(config().getBoolean("materials.mining.enabled", true)) + ", 낚시 " + onOff(config().getBoolean("materials.fishing.enabled", true))
                + ", 제작 " + onOff(config().getBoolean("materials.crafting.enabled", true)) + ", 분해 " + onOff(config().getBoolean("materials.dismantle.enabled", true)) + ", 룬 " + onOff(darkforest.runeService().enabled()));
    }

    private Outcome startAvatars() {
        if (darkforest.auth() == null) return Outcome.skip("디스코드 인증 모듈이 시작되지 않음");
        darkforest.startAvatars();
        if (!config().getBoolean("avatar.enabled", true)) {
            return Outcome.off("players.yml avatar.enabled=false. 남은 데이터는 접속할 때 복구합니다");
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
            lines.add("엔드 개방 스케줄: 현재 " + darkforest.endAccess().state() + ", 다음 개방 " + darkforest.endAccess().nextOpeningText());
            String zone = config().getString("end-access.timezone", "UTC");
            try {
                //noinspection ResultOfMethodCallIgnored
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
        // 창은 명령어와 별개로 모듈마다 연결 (다른 모듈이 실패해도 모루와 인챈트 테이블은 동작)
        if (enhanceReady) {
            EnhanceGui gui = new EnhanceGui(darkforest);
            gui.register();
            darkforest.enhance().gui(gui);
        }
        if (enchantReady) {
            EnchantGui gui = new EnchantGui(darkforest);
            gui.register();
            darkforest.enchant().gui(gui);
            listen(new EnchantGuardListener(darkforest.enchantEngine(), darkforest.enchant()));
        }
        new DarkforestCommand(darkforest).register(enhanceReady, enchantReady, sender -> report.send(sender));
        return Outcome.ok("/darkforest 등록");
    }

    private Outcome checkIntegrations() {
        if (plugin.getServer().getPluginManager().getPlugin("Vault") != null) {
            return Outcome.ok("Vault " + version("Vault") + " 감지");
        }
        CostType money = darkforest.costs().get("money");
        return money != null && darkforest.costs().isEnabled(money)
                ? Outcome.warn("Vault 없음. money 비용은 지불할 수 없습니다") : Outcome.off("Vault 없음");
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
                lines.add(label + " 비활성: " + effect.id() + " (config.yml registry." + section + "." + effect.id() + ")");
                continue;
            }
            on++;
            if (effect.groups().isEmpty()) {
                lines.add(label + " 대상 없음: " + effect.id() + " (abilities.yml 의 " + effect.folder() + "." + effect.id() + ".targets 확인)");
            }
        }
        return on + "/" + effects.size();
    }

    @SuppressWarnings("DataFlowIssue") // 설치된 플러그인만 전달함
    private String version(String name) {
        return plugin.getServer().getPluginManager().getPlugin(name).getDescription().getVersion();
    }

    private void listen(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    private FileConfiguration config() { return plugin.getConfig(); }
    private static String onOff(boolean value) { return value ? "켜짐" : "꺼짐"; }
}
