package io.github.lumpq.darkforest;

import io.github.lumpq.darkforest.adapter.PaperAdapterRegistry;
import io.github.lumpq.darkforest.adapter.PaperAdapters;
import io.github.lumpq.darkforest.auth.AuthCommand;
import io.github.lumpq.darkforest.auth.AuthListener;
import io.github.lumpq.darkforest.auth.AuthService;
import io.github.lumpq.darkforest.auth.AuthSettings;
import io.github.lumpq.darkforest.avatar.AvatarListener;
import io.github.lumpq.darkforest.avatar.AvatarManager;
import io.github.lumpq.darkforest.avatar.AvatarMenuListener;
import io.github.lumpq.darkforest.command.DarkforestCommand;
import io.github.lumpq.darkforest.common.Common;
import io.github.lumpq.darkforest.common.cost.*;
import io.github.lumpq.darkforest.config.ConfigMigrator;
import io.github.lumpq.darkforest.enchant.Enchant;
import io.github.lumpq.darkforest.enchant.EnchantCommand;
import io.github.lumpq.darkforest.enchant.EnchantGui;
import io.github.lumpq.darkforest.enchant.api.EnchantApiEngine;
import io.github.lumpq.darkforest.enchant.engine.EnchantGuardListener;
import io.github.lumpq.darkforest.enhance.api.AttributeStat;
import io.github.lumpq.darkforest.enhance.api.EnhanceApiEngine;
import io.github.lumpq.darkforest.enhance.api.EnhanceEffect;
import io.github.lumpq.darkforest.enhance.api.EnhanceSkill;
import io.github.lumpq.darkforest.enhance.api.EnhanceStat;
import io.github.lumpq.darkforest.enhance.engine.JoinListener;
import io.github.lumpq.darkforest.enhance.engine.ProjectileTagListener;
import io.github.lumpq.darkforest.enhance.engine.StatTicker;
import io.github.lumpq.darkforest.enhance.skill.*;
import io.github.lumpq.darkforest.enhance.stat.DamageStat;
import io.github.lumpq.darkforest.enhance.stat.ProjectileCountStat;
import io.github.lumpq.darkforest.enhance.Enhance;
import io.github.lumpq.darkforest.enhance.EnhanceCommand;
import io.github.lumpq.darkforest.enhance.EnhanceGui;
import io.github.lumpq.darkforest.game.GameRuleModule;
import io.github.lumpq.darkforest.game.ender.*;
import io.github.lumpq.darkforest.game.nether.NetherListener;
import io.github.lumpq.darkforest.pack.Pack;
import io.github.lumpq.darkforest.pack.PackBuilder;
import io.github.lumpq.darkforest.pack.PackCommand;
import io.github.lumpq.darkforest.pack.PackConfig;
import io.github.lumpq.darkforest.pack.PackListener;
import io.github.lumpq.darkforest.scheduler.Schedular;
import io.github.lumpq.darkforest.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Darkforest 코어 플러그인 클래스.
 *
 * <p>모듈(강화, 인챈트, 리소스팩, 인증, 아바타, 엔드/네더 …)을 하나씩 독립적으로 시작하고,
 * 각 모듈이 정상(OK) / 비활성(OFF) / 경고(WARN) / 실패(FAIL) / 건너뜀(SKIP) 중 어떤 상태인지
 * 콘솔에 "시작 보고서"로 출력합니다. 한 모듈이 실패해도 나머지 모듈은 계속 시작합니다.
 * 같은 보고서는 게임/콘솔에서 {@code /darkforest status} 로 다시 볼 수 있습니다.
 */
public class Darkforest extends JavaPlugin {
    private static final String TAG = "[시작 보고] ";
    private static final int WIDTH = 64;
    private static final int CONFIG_VERSION = 4;

    // ------------------------------------------------------------ 시작 보고서 모델
    public enum ModuleState { OK, OFF, WARN, FAIL, SKIP }

    /** 시작 보고서의 한 줄(모듈 하나). */
    public record ModuleStatus(String module, ModuleState state, String summary, List<String> lines, long millis) {}

    private record Outcome(ModuleState state, String summary, List<String> lines) {
        static Outcome ok(String summary, String... lines) { return new Outcome(ModuleState.OK, summary, List.of(lines)); }
        static Outcome off(String summary, String... lines) { return new Outcome(ModuleState.OFF, summary, List.of(lines)); }
        static Outcome warn(String summary, String... lines) { return new Outcome(ModuleState.WARN, summary, List.of(lines)); }
        static Outcome skip(String summary, String... lines) { return new Outcome(ModuleState.SKIP, summary, List.of(lines)); }
        static Outcome of(boolean warn, String summary, List<String> lines) {
            return new Outcome(warn ? ModuleState.WARN : ModuleState.OK, summary, List.copyOf(lines));
        }
    }

    @FunctionalInterface
    private interface Step {
        Outcome run() throws Exception;
    }

    /** onEnable 도중과 직후에 이 플러그인 로거로 나온 경고/오류를 모아 보고서에 덧붙입니다. */
    private static final class WarnCapture extends Handler {
        private final List<String> lines = new CopyOnWriteArrayList<>();
        private volatile boolean suppressed;
        volatile boolean discordReady;

        void suppress(boolean value) { suppressed = value; }

        List<String> snapshot() { return List.copyOf(lines); }

        @Override
        public void publish(LogRecord record) {
            if (record == null || suppressed) return;
            String message = record.getMessage() == null ? "" : record.getMessage();
            if (message.startsWith(TAG)) return;
            int level = record.getLevel().intValue();
            if (level >= Level.WARNING.intValue()) {
                lines.add((level >= Level.SEVERE.intValue() ? "[오류] " : "[경고] ") + message);
            } else if (message.contains("디스코드 봇 준비 완료")) {
                discordReady = true;
            }
        }

        @Override public void flush() { }

        @Override public void close() { }
    }

    /** 주기 작업이 매 틱 예외를 던져도 콘솔이 도배되지 않도록 첫 번째와 이후 300번째마다만 기록합니다. */
    private final class TickGuard {
        private final String name;
        private final Runnable body;
        private long failures;

        TickGuard(String name, Runnable body) {
            this.name = name;
            this.body = body;
        }

        void run() {
            try {
                body.run();
            } catch (RuntimeException | LinkageError e) {
                if (failures++ % 300 == 0) {
                    getLogger().log(Level.SEVERE, TAG + name + " 주기 작업 오류 (누적 " + failures + "회)", e);
                }
            }
        }
    }

    // ------------------------------------------------------------ 필드 (기존 공개 필드는 그대로 유지)
    private StatTicker ticker;
    private Schedular.TaskHandle endTask;
    private Schedular.TaskHandle netherTask;
    private Schedular.TaskHandle onlineNamesTask;
    private Schedular.TaskHandle statTask;

    public EndAccess access;
    public EndListener endListener;
    public NetherListener netherListener;
    public DragonSkills skills;
    public AuthService auth;
    public AvatarManager avatars;
    public GameRuleModule gameRules;
    public static Darkforest darkforest;

    private final List<ModuleStatus> statuses = new ArrayList<>();
    private WarnCapture capture;
    private long startedNanos;
    private boolean enhanceReady;
    private boolean enchantReady;
    private boolean botExpected;
    private int printedCaptured;

    // ------------------------------------------------------------ 시작
    @Override
    public void onEnable() {
        startedNanos = System.nanoTime();
        darkforest = this;
        statuses.clear();
        capture = new WarnCapture();
        getLogger().addHandler(capture);

        // ---- 핵심: 하나라도 실패하면 더 진행하지 않고 플러그인을 끕니다.
        if (!bootCore()) {
            printReport(true);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // ---- 기능 모듈: 서로 독립적으로 시작 (실패해도 다음 모듈 계속)
        enhanceReady = run("강화 (Enhance)", this::startEnhance);
        run("리소스팩 (Pack)", this::startPack);
        enchantReady = run("랜덤 인챈트", this::startEnchant);
        run("게임룰 / 핑 표시", this::startGameRules);
        run("디스코드 인증", this::startAuth);
        run("접속 종료 아바타", this::startAvatar);
        run("능력치 검사 / 투사체", this::startStatEngine);
        run("엔드 / 네더 / 드래곤", this::startEndNether);
        run("GUI / 명령어", this::startCommands);
        run("외부 연동 (Vault)", this::checkIntegrations);
        run("확장 API 서비스", this::startApi);

        // costs.yml 은 외부 플러그인이 비용 종류를 등록한 뒤(모든 플러그인이 켜진 첫 틱)에 한 번 더 검사
        Schedular.runGlobal(this, () -> Enhance.reloadCosts(true));
        // 같은 틱, 위 작업 바로 뒤: 후속 점검(애드온 등록 현황, Vault 경제 등)
        Schedular.runGlobal(this, this::lateCheck);
        // 10초 뒤: 비동기로 시작하는 것들(디스코드 봇 등)의 결과
        Bukkit.getScheduler().runTaskLater(this, this::asyncCheck, 200L);

        printReport(false);
    }

    @Override
    public void onDisable() {
        // 한 단계가 실패해도 나머지 정리는 계속합니다 (예: 종료 중 스케줄러 거부 예외).
        safely("온라인 이름 갱신", () -> { if (onlineNamesTask != null) onlineNamesTask.cancel(); });
        safely("반복 작업", this::stopTasks);
        safely("능력치 검사 작업", () -> { if (statTask != null) statTask.cancel(); });
        safely("이름표 패킷", () -> io.github.lumpq.darkforest.auth.NameTagPackets.unregister(this));
        safely("게임룰", () -> { if (gameRules != null) gameRules.stop(); });
        safely("아바타", () -> { if (avatars != null) avatars.shutdown(); });
        safely("디스코드 인증", () -> { if (auth != null) auth.shutdown(); });
        safely("능력치 검사", () -> { if (ticker != null) ticker.shutdown(); });
        safely("강화 API", EnhanceApiEngine::shutdown);
        safely("리소스팩", Pack::shutdown);
        if (capture != null) getLogger().removeHandler(capture);
        darkforest = null;
    }

    // ------------------------------------------------------------ 모듈 시작 단계
    private boolean bootCore() {
        boolean ok = run("Paper 버전 어댑터", () -> {
            PaperAdapterRegistry adapters;
            try {
                adapters = PaperAdapters.initialize(getClass().getClassLoader());
            } catch (RuntimeException e) {
                throw new IllegalStateException("지원하지 않는 서버 버전입니다: Minecraft " + Bukkit.getMinecraftVersion() + " / 지원 버전: " + supportedVersions(), e);
            }
            return Outcome.ok("Minecraft " + adapters.minecraftVersion(),
                    "버전별 구현: " + adapters.nameTag().getClass().getPackageName(),
                    "어댑터 8종 로드 (enchant, registry, item, avatar, text, attribute, nametag, pack)");
        });
        if (!ok) return false;

        return run("스케줄러 / 설정 파일", () -> {
            Schedular.initialize(this);
            Schedular.refreshOnlineNames();
            onlineNamesTask = Schedular.runGlobalTimer(this, Schedular::refreshOnlineNames, 1L, 20L);
            Common.init(this);        // 강화/랜덤 인챈트 공용 도구
            saveDefaultConfig();      // config.yml (registry 포함)
            ConfigMigrator.Result migration = migrateConfigFile();
            reloadConfig();

            List<String> lines = new ArrayList<>();
            if (migration.addedKeys() > 0) lines.add("config.yml 새 기본 옵션 " + migration.addedKeys() + "개를 기존 값 보존 후 병합했습니다");
            if (migration.previousVersion() > CONFIG_VERSION) lines.add("config.yml 버전이 플러그인보다 높아 파일을 수정하지 않았습니다 (" + migration.previousVersion() + ")");
            else if (migration.previousVersion() < CONFIG_VERSION) lines.add("config.yml 설정 구조를 " + migration.previousVersion() + " → " + CONFIG_VERSION + "로 갱신했습니다");
            if (getConfig().getBoolean("debug", false)) lines.add("debug: true — 상세 디버그 로그가 출력됩니다");
            return Outcome.ok("플러그인 폴더 plugins/" + getName(), lines.toArray(String[]::new));
        });
    }

    private Outcome startEnhance() {
        Enhance.init(this);    // common.yml, enhance/enhance.yml, enhance/items.yml
        EnhanceApiEngine.init(this);
        registerBuiltins();

        if (!EnhanceApiEngine.isActive()) {
            return Outcome.off("config.yml enhance.enabled=false — 강화 GUI·능력치·특수 능력이 모두 꺼져 있습니다");
        }
        List<String> lines = new ArrayList<>();
        int[] stats = inspect("능력치", "stats", EnhanceApiEngine.stats(), lines);
        int[] skillsCount = inspect("특수 능력", "skills", EnhanceApiEngine.skills(), lines);
        int costsOn = 0;
        Collection<CostType> costTypes = EnhanceApiEngine.costTypes();
        for (CostType type : costTypes) {
            if (EnhanceApiEngine.costEnabled(type)) costsOn++;
            else lines.add("비용 종류 비활성: " + type.id() + " (config.yml registry.costs." + type.id() + ")");
        }
        boolean warn = stats[2] + skillsCount[2] > 0;
        String summary = "능력치 " + stats[0] + "/" + stats[1]
                + ", 특수 능력 " + skillsCount[0] + "/" + skillsCount[1]
                + ", 비용 " + costsOn + "/" + costTypes.size()
                + ", 최대 " + Enhance.config().maxLevel() + "강";
        return Outcome.of(warn, summary, lines);
    }

    private Outcome startPack() {
        long t = System.nanoTime();
        Pack.init(this);       // pack.yml, pack/  (시작 빌드는 메인 스레드에서 실행됩니다)
        long elapsed = (System.nanoTime() - t) / 1_000_000L;
        if (!Pack.enabled()) return Outcome.off("pack.yml enabled=false — 리소스팩을 만들지 않습니다");

        PackConfig cfg = Pack.config();
        List<String> lines = new ArrayList<>();
        boolean warn = false;
        PackBuilder.Result last = Pack.lastBuild();
        if (cfg.buildOnStart) {
            if (last == null) {
                warn = true;
                lines.add("시작 빌드 실패 — 위의 [pack] 경고를 확인하세요");
            } else {
                lines.add("빌드: 파일 " + last.files() + "개, 글리프 " + last.glyphs() + "개, " + last.millis() + "ms");
            }
        } else {
            lines.add("시작 시 자동 빌드 꺼짐 (pack.yml build.on-start=false)");
        }
        if (elapsed > 2000) {
            lines.add("리소스팩 처리가 메인 스레드를 " + elapsed + "ms 막았습니다 (build.on-start=false 권장)");
        }
        lines.add("호스팅: " + (cfg.host.enabled() ? cfg.host.bind() + ":" + cfg.host.port() : "꺼짐"));
        lines.add("자동 전송: " + (cfg.send.enabled() ? "켜짐" : "꺼짐"));
        boolean noUrl = cfg.send.url() == null || cfg.send.url().isBlank();
        boolean noPublicUrl = cfg.host.publicUrl() == null || cfg.host.publicUrl().isBlank();
        if (cfg.send.enabled() && !cfg.host.enabled() && noUrl) {
            warn = true;
            lines.add("자동 전송이 켜져 있지만 호스팅이 꺼져 있고 send.url 도 비어 있어 전송할 주소가 없습니다");
        }
        if (cfg.send.enabled() && cfg.host.enabled() && noPublicUrl && noUrl) {
            warn = true;
            lines.add("호스팅은 켜져 있으나 public-url 이 비어 있어 플레이어가 받을 수 없을 수 있습니다");
        }
        return Outcome.of(warn, "pack.yml 활성", lines);
    }

    private Outcome startEnchant() {
        EnchantApiEngine.init(this);
        Enchant.init(this);    // enchant/enchant.yml
        if (!EnchantApiEngine.isActive()) {
            return Outcome.off("config.yml enchant.enabled=false — 인챈트 테이블은 바닐라로 동작합니다");
        }
        return Outcome.ok("최대 슬롯 " + EnchantApiEngine.maxCapacity() + "개");
    }

    private Outcome startGameRules() {
        gameRules = new GameRuleModule(this);
        // 원래 코드에서는 등록이 빠져 있어 새로 로드되는 월드에 게임룰이 적용되지 않았습니다.
        getServer().getPluginManager().registerEvents(gameRules, this);
        gameRules.start();

        boolean rules = getConfig().getBoolean("gamerules.enabled", true);
        boolean ping = getConfig().getBoolean("gamerules.ping-display.enabled", true);
        String pingText = "탭 핑 표시: " + (ping ? "켜짐" : "꺼짐");
        if (!rules) {
            return Outcome.off("config.yml gamerules.enabled=false — 게임룰을 건드리지 않습니다", pingText);
        }
        return Outcome.ok("게임룰 동기화 켜짐", pingText, "일부 게임룰을 이 서버 버전에서 찾지 못하면 아래 '경고/오류 모음'에 표시됩니다");
    }

    private Outcome startAuth() {
        PluginManager pm = getServer().getPluginManager();
        auth = new AuthService(this);
        auth.start();
        pm.registerEvents(new AuthListener(auth), this);

        AuthSettings settings = auth.settings();
        if (!settings.enabled()) {
            return Outcome.off("config.yml auth.enabled=false — 누구나 접속 가능, 디스코드 봇은 꺼져 있습니다");
        }
        List<String> lines = new ArrayList<>();
        boolean warn = false;
        int users = auth.store().all().size();
        lines.add("등록된 사용자 " + users + "명, OP 우회 " + (settings.bypassOps() ? "켜짐" : "꺼짐"));
        if (users == 0 && !settings.bypassOps()) {
            warn = true;
            lines.add("등록된 사용자가 없고 OP 우회도 꺼져 있어 지금은 아무도 접속할 수 없습니다 " + "(콘솔: darkforest auth register <마크닉네임> <userName>)");
        }
        boolean noToken = settings.token().isEmpty() || settings.guildId().isEmpty();
        if (noToken) {
            warn = true;
            lines.add("디스코드 봇 꺼짐: auth.discord.token / guild-id 가 비어 있습니다");
        } else if (isClassMissing("net.dv8tion.jda.api.JDA")) {
            warn = true;
            lines.add("JDA 라이브러리를 찾을 수 없어 디스코드 봇을 시작할 수 없습니다 (JAR 구성 확인)");
        } else {
            botExpected = true;
            lines.add("디스코드 봇: 비동기로 시작 중 — 연결 결과는 10초 뒤 '비동기 시작 결과'에 표시됩니다");
        }
        boolean nameTag = getConfig().getBoolean("auth.rename.nametag", true);
        lines.add("머리 위 이름표 변경: " + (nameTag ? "켜짐" : "꺼짐")
                + (nameTag && !settings.renameMinecraft() ? " (auth.rename.minecraft=false 이므로 실제로는 적용되지 않음)" : ""));
        return Outcome.of(warn, "auth.enabled=true", lines);
    }

    private Outcome startAvatar() {
        if (auth == null) return Outcome.skip("디스코드 인증 모듈이 시작되지 않아 건너뜀");
        PluginManager pm = getServer().getPluginManager();
        avatars = new AvatarManager(this, auth);
        avatars.start();
        pm.registerEvents(new AvatarListener(avatars), this);
        pm.registerEvents(new AvatarMenuListener(avatars), this);

        if (!getConfig().getBoolean("avatar.enabled", true)) {
            return Outcome.off("config.yml avatar.enabled=false — 새 아바타를 만들지 않습니다 (남은 데이터는 접속 시 복구)");
        }
        List<String> lines = new ArrayList<>();
        boolean warn = false;
        boolean registeredOnly = getConfig().getBoolean("avatar.registered-only", true);
        lines.add("등록자만 아바타 생성: " + (registeredOnly ? "예" : "아니오"));
        if (registeredOnly && !auth.settings().enabled()) {
            lines.add("auth.enabled=false 상태라 새 등록이 없으므로, 이전에 등록된 사용자만 아바타가 생깁니다 "
                    + "(전원에게 만들려면 avatar.registered-only: false)");
        }
        if (isClassMissing("org.bukkit.entity.Mannequin")) {
            warn = true;
            lines.add("이 서버에는 Mannequin 엔티티 API가 없어 아바타를 소환할 수 없습니다");
        }
        if (getConfig().getBoolean("avatar.keep-chunk-loaded", false)) {
            lines.add("keep-chunk-loaded 켜짐 — 인원이 많으면 부하가 늘 수 있습니다");
        }
        return Outcome.of(warn, "avatar.enabled=true", lines);
    }

    private Outcome startStatEngine() {
        if (!enhanceReady) return Outcome.skip("강화 모듈이 시작되지 않아 건너뜀");
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvents(new ProjectileTagListener(), this);
        pm.registerEvents(new JoinListener(this), this);
        ticker = new StatTicker(this);
        pm.registerEvents(ticker, this);
        long interval = Math.max(1L, Enhance.config().statTickInterval());
        statTask = Schedular.runGlobalTimer(this, ticker, 1L, interval);

        List<String> lines = new ArrayList<>();
        if (interval <= 2L) {
            lines.add("장비 검사가 " + interval + "틱마다 실행됩니다. 접속자가 많다면 enhance/enhance.yml 의 검사 주기를 늘리세요");
        }
        return Outcome.ok("장비 검사 " + interval + "틱 주기", lines.toArray(String[]::new));
    }

    /** Reapplies the configured fallback polling interval after enhance settings are reloaded. */
    public void reloadStatTicker() {
        if (ticker == null || !enhanceReady) return;
        if (statTask != null) statTask.cancel();
        long interval = Math.max(1L, Enhance.config().statTickInterval());
        statTask = Schedular.runGlobalTimer(this, ticker, 1L, interval);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    private Outcome startEndNether() {
        PluginManager pm = getServer().getPluginManager();
        access = new EndAccess(this);
        endListener = new EndListener(this, access);
        skills = new DragonSkills(this);
        netherListener = new NetherListener(this);

        pm.registerEvents(endListener, this);
        pm.registerEvents(new DragonListener(this, access), this);
        pm.registerEvents(netherListener, this);
        startTasks();

        List<String> lines = new ArrayList<>();
        boolean warn = false;
        boolean schedule = getConfig().getBoolean("end-access.enabled", true);
        if (schedule) {
            int count = getConfig().getList("end-access.schedules", List.of()).size();
            lines.add("엔드 개방 스케줄 " + count + "개 — 현재 " + access.state()
                    + ", 다음 개방 " + access.nextOpeningText());
            if (count == 0) lines.add("스케줄이 비어 있어 엔드는 항상 열려 있습니다");
            String zone = getConfig().getString("end-access.timezone", "UTC");
            try {
                ZoneId.of(zone);
            } catch (DateTimeException e) {
                warn = true;
                lines.add("end-access.timezone 값이 올바르지 않습니다: \"" + zone + "\" (예: Asia/Seoul)");
            }
        } else {
            lines.add("엔드 개방 스케줄 꺼짐 — 항상 열려 있음 (드래곤 처치 폐쇄는 별도)");
        }
        lines.add("드래곤 처치 후 엔드 폐쇄: " + onOff("end-close.enabled"));
        lines.add("네더 화염 규칙: " + onOff("nether-fire.enabled")
                + " / 워든 드롭: " + onOff("warden-drop.enabled"));
        return Outcome.of(warn, "엔드 / 네더 규칙 시작", lines);
    }

    private Outcome startCommands() {
        PluginManager pm = getServer().getPluginManager();
        List<String> lines = new ArrayList<>();
        boolean warn = false;

        EnhanceGui enhanceGui;
        EnchantGui enchantGui;
        EnhanceCommand enhanceCommand = null;
        EnchantCommand enchantCommand = null;
        PackCommand packCommand = null;
        EndCommand endCommand = null;
        AuthCommand authCommand = null;

        try {
            enhanceGui = new EnhanceGui();
            pm.registerEvents(enhanceGui, this);
            enhanceCommand = new EnhanceCommand(enhanceGui);
        } catch (Exception | LinkageError e) {
            warn = true;
            lines.add("강화 GUI/명령어 실패: " + summary(e));
            getLogger().log(Level.SEVERE, TAG + "강화 GUI/명령어 초기화 실패", e);
        }
        try {
            pm.registerEvents(new PackListener(this), this);
            packCommand = new PackCommand();
        } catch (Exception | LinkageError e) {
            warn = true;
            lines.add("리소스팩 리스너/명령어 실패: " + summary(e));
            getLogger().log(Level.SEVERE, TAG + "리소스팩 리스너/명령어 초기화 실패", e);
        }
        try {
            enchantGui = new EnchantGui();
            pm.registerEvents(enchantGui, this);
            pm.registerEvents(new EnchantGuardListener(), this);
            enchantCommand = new EnchantCommand(enchantGui);
        } catch (Exception | LinkageError e) {
            warn = true;
            lines.add("인챈트 GUI/명령어 실패: " + summary(e));
            getLogger().log(Level.SEVERE, TAG + "인챈트 GUI/명령어 초기화 실패", e);
        }
        try {
            endCommand = new EndCommand(this);
            authCommand = auth == null ? null : new AuthCommand(this, auth);
        } catch (Exception | LinkageError e) {
            warn = true;
            lines.add("엔드/인증 명령어 실패: " + summary(e));
            getLogger().log(Level.SEVERE, TAG + "엔드/인증 명령어 초기화 실패", e);
        }

        DarkforestCommand root = null;
        if (enhanceCommand != null && enchantCommand != null && packCommand != null
                && endCommand != null && authCommand != null) {
            root = new DarkforestCommand(this, enhanceCommand, enchantCommand, packCommand, endCommand, authCommand);
        } else {
            warn = true;
            lines.add("일부 하위 명령어를 만들지 못해 /darkforest 는 status 만 동작합니다");
        }

        PluginCommand df = getCommand("darkforest");
        if (df == null) {
            throw new IllegalStateException("plugin.yml 에 darkforest 명령어가 없습니다");
        }
        installRootCommand(df, root);
        lines.add("/darkforest status — 이 시작 보고서를 다시 봅니다 (darkforest.admin)");
        return Outcome.of(warn, "/darkforest 등록", lines);
    }

    private Outcome checkIntegrations() {
        Plugin vault = getServer().getPluginManager().getPlugin("Vault");
        boolean moneyOn = false;
        CostType money = enhanceReady ? EnhanceApiEngine.costType("money") : null;
        if (money != null) moneyOn = EnhanceApiEngine.costEnabled(money);
        if (vault == null) {
            if (moneyOn) {
                return Outcome.warn("Vault 없음",
                        "money 비용이 켜져 있지만 Vault 가 없어 돈 비용은 사용할 수 없습니다 (비용에 money 를 쓰지 않으면 무시해도 됩니다)");
            }
            return Outcome.off("Vault 없음 — money 비용만 사용할 수 없습니다 (선택 사항)");
        }
        return Outcome.ok("Vault " + vault.getPluginMeta().getVersion() + " 감지",
                "경제 플러그인 연결 여부는 서버 시작 직후 '후속 점검'에서 확인합니다");
    }

    private Outcome startApi() {
        if (!enhanceReady || !enchantReady) {
            return Outcome.skip("강화/인챈트 모듈이 준비되지 않아 DarkforestApi 서비스를 등록하지 않음",
                    "강화: " + (enhanceReady ? "OK" : "실패") + " / 인챈트: " + (enchantReady ? "OK" : "실패"));
        }
        if (!registerApiService()) {
            return Outcome.warn("API 서비스 구현이 연결되지 않았습니다 (darkforest-plugin 의 Bootstrap 없이 core 만 로드됨?)");
        }
        return Outcome.ok("DarkforestApi 서비스 등록 (애드온은 depend: [Darkforest] 필요)");
    }

    /**
     * 플러그인(통합 JAR) 모듈이 DarkforestApi 구현을 ServicesManager 에 등록하도록 재정의합니다.
     *
     * @return 등록했으면 true
     */
    protected boolean registerApiService() {
        return false;
    }

    // ------------------------------------------------------------ 내장 효과 등록
    private void registerBuiltins() {
        // 강화 비용 종류 - 세부 설정은 costs.yml, 사용 여부는 config.yml registry.costs
        EnhanceApiEngine.registerCostType(new ItemCostType(this));
        EnhanceApiEngine.registerCostType(new ExpCostType(this, ExpCostType.Unit.LEVEL));
        EnhanceApiEngine.registerCostType(new ExpCostType(this, ExpCostType.Unit.POINTS));
        EnhanceApiEngine.registerCostType(new FoodCostType(this));
        EnhanceApiEngine.registerCostType(new HealthCostType(this));
        EnhanceApiEngine.registerCostType(new MoneyCostType(this));

        // 능력치 (id, 기본 attribute, 기본 단위) - 세부 설정은 enhance/attributes/<id>.yml
        EnhanceApiEngine.registerStat(new AttributeStat(this, "attack-speed", "attack_speed", AttributeStat.Mode.PERCENT));
        EnhanceApiEngine.registerStat(new DamageStat(this));
        EnhanceApiEngine.registerStat(new AttributeStat(this, "mining-efficiency", "block_break_speed", AttributeStat.Mode.PERCENT));
        EnhanceApiEngine.registerStat(new ProjectileCountStat(this));
        EnhanceApiEngine.registerStat(new AttributeStat(this, "max-health", "max_health", AttributeStat.Mode.FLAT));
        EnhanceApiEngine.registerStat(new AttributeStat(this, "armor", "armor", AttributeStat.Mode.FLAT));
        EnhanceApiEngine.registerStat(new AttributeStat(this, "move-speed", "movement_speed", AttributeStat.Mode.PERCENT));

        // 특수 능력 - 세부 설정은 enhance/skills/<id>.yml
        EnhanceApiEngine.registerSkill(new IgnoreInvulnerabilitySkill(this));
        EnhanceApiEngine.registerSkill(new ShieldSkill(this, "shield-delete", ShieldSkill.Action.DELETE));
        EnhanceApiEngine.registerSkill(new ShieldSkill(this, "shield-break", ShieldSkill.Action.BREAK));
        EnhanceApiEngine.registerSkill(new ArmorIgnoreSkill(this));
        EnhanceApiEngine.registerSkill(new StunSkill(this));
        EnhanceApiEngine.registerSkill(new DoubleDropSkill(this));
        EnhanceApiEngine.registerSkill(new AutoPickupSkill(this));
        EnhanceApiEngine.registerSkill(new ThunderStrikeSkill(this));
        EnhanceApiEngine.registerSkill(new DamageImmunitySkill(this));
        EnhanceApiEngine.registerSkill(new DamageReductionSkill(this));
        EnhanceApiEngine.registerSkill(new ThornsSkill(this));
        EnhanceApiEngine.registerSkill(new DoubleJumpSkill(this));
        EnhanceApiEngine.registerSkill(new UnbreakableSkill(this));
        EnhanceApiEngine.registerSkill(new LifeStealSkill(this));
    }

    // ------------------------------------------------------------ 반복 작업
    /** 엔드/네더 반복 작업을 (다시) 시작합니다. StatTicker 등 다른 작업은 건드리지 않습니다. */
    public void startTasks() {
        stopTasks();
        // 1초마다: 엔드 폐쇄 판정 / 플레이어 퇴장·구역 제한 / 드래곤 스킬
        if (access != null && endListener != null && skills != null) {
            TickGuard accessGuard = new TickGuard("엔드 접근", access::tick);
            TickGuard listenerGuard = new TickGuard("엔드 구역", endListener::tick);
            TickGuard skillGuard = new TickGuard("드래곤 스킬", skills::tick);
            endTask = Schedular.runGlobalTimer(this, () -> {
                accessGuard.run();
                listenerGuard.run();
                skillGuard.run();
            }, 20L, 20L);
        }
        if (netherListener != null) {
            long n = Math.max(1L, getConfig().getLong("nether-fire.check-interval-ticks", 20L));
            TickGuard netherGuard = new TickGuard("네더 화염", netherListener::tick);
            netherTask = Schedular.runGlobalTimer(this, netherGuard::run, n, n);
        }
    }

    private void stopTasks() {
        if (endTask != null) { endTask.cancel(); endTask = null; }
        if (netherTask != null) { netherTask.cancel(); netherTask = null; }
    }

    /** Reloads the main config after merging newly introduced defaults without discarding operator values. */
    public void reloadManagedConfig() {
        try {
            migrateConfigFile();
            reloadConfig();
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("config.yml 마이그레이션 실패: " + e.getMessage(), e);
        }
    }

    private ConfigMigrator.Result migrateConfigFile() throws IOException, InvalidConfigurationException {
        File file = new File(getDataFolder(), "config.yml");
        YamlConfiguration current = new YamlConfiguration();
        current.options().parseComments(true);
        current.load(file);

        YamlConfiguration defaults;
        try (InputStream input = getResource("config.yml")) {
            if (input == null) throw new IOException("JAR에 기본 config.yml 이 없습니다");
            InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
            defaults = new YamlConfiguration();
            defaults.options().parseComments(true);
            defaults.load(reader);
        }

        ConfigMigrator.Result result = ConfigMigrator.migrate(current, defaults, CONFIG_VERSION);
        if (result.changed()) current.save(file);
        return result;
    }

    // ------------------------------------------------------------ 메시지
    public void send(CommandSender to, String key, TagResolver... resolvers) {
        String body = getConfig().getString("messages." + key, "");
        if (body.isBlank()) return;
        String prefix = getConfig().getString("messages.prefix", "");
        TextUtil.send(to, MiniMessage.miniMessage().deserialize(prefix + body, resolvers));
    }

    // ------------------------------------------------------------ 시작 보고서
    /** 읽기 전용 시작 보고서. 다른 모듈/애드온 진단 용도로도 쓸 수 있습니다. */
    @SuppressWarnings("unused")
    public List<ModuleStatus> startupStatus() {
        return Collections.unmodifiableList(statuses);
    }

    private boolean run(String module, Step step) {
        long t = System.nanoTime();
        try {
            Outcome outcome = step.run();
            addStatus(module, outcome.state(), outcome.summary(), outcome.lines(), t);
            return true;
        } catch (Exception | LinkageError e) {
            getLogger().log(Level.SEVERE, TAG + module + " 초기화 실패", e);
            addStatus(module, ModuleState.FAIL, summary(e), List.of(), t);
            return false;
        }
    }

    private void addStatus(String module, ModuleState state, String summary, List<String> lines, long startNanos) {
        statuses.add(new ModuleStatus(module, state, summary, List.copyOf(lines),
                (System.nanoTime() - startNanos) / 1_000_000L));
    }

    private void printReport(boolean aborted) {
        capture.suppress(true);
        try {
            Logger log = getLogger();
            String bar = "=".repeat(WIDTH);
            log.info(bar);
            log.info(" Darkforest v" + getPluginMeta().getVersion() + " 시작 보고서" + (aborted ? " — 시작 중단" : ""));
            log.info(" 서버 : " + Bukkit.getName() + " " + Bukkit.getVersion());
            log.info(" 환경 : Minecraft " + Bukkit.getMinecraftVersion() + " / Java "
                    + System.getProperty("java.version") + " / online-mode=" + Bukkit.getOnlineMode());
            log.info("-".repeat(WIDTH));
            int[] counts = new int[ModuleState.values().length];
            for (ModuleStatus s : statuses) {
                counts[s.state().ordinal()]++;
                Level level = switch (s.state()) {
                    case FAIL -> Level.SEVERE;
                    case WARN -> Level.WARNING;
                    default -> Level.INFO;
                };
                log.log(level, label(s.state()) + " " + s.module() + " — " + s.summary() + " (" + s.millis() + "ms)");
                for (String line : s.lines()) log.log(level, "         · " + line);
            }
            log.info("-".repeat(WIDTH));
            log.info(" 요약: 정상 " + counts[ModuleState.OK.ordinal()]
                    + " / 비활성 " + counts[ModuleState.OFF.ordinal()]
                    + " / 경고 " + counts[ModuleState.WARN.ordinal()]
                    + " / 실패 " + counts[ModuleState.FAIL.ordinal()]
                    + " / 건너뜀 " + counts[ModuleState.SKIP.ordinal()]
                    + " — " + (System.nanoTime() - startedNanos) / 1_000_000L + "ms");
            if (counts[ModuleState.FAIL.ordinal()] > 0) {
                log.severe(" 실패한 모듈의 원인은 위쪽의 '" + TAG.trim() + " … 초기화 실패' 스택트레이스를 확인하세요.");
            }
            if (!aborted) log.info(" /darkforest status 로 이 보고서를 다시 볼 수 있습니다.");
            log.info(bar);
        } finally {
            capture.suppress(false);
        }
    }

    /** 모든 플러그인이 켜진 직후(첫 틱): 애드온 등록 현황과 Vault 경제, 그리고 그때까지 모인 경고/오류. */
    private void lateCheck() {
        capture.suppress(true);
        try {
            Logger log = getLogger();
            List<String> addons = new ArrayList<>();
            if (enhanceReady) {
                for (EnhanceStat s : EnhanceApiEngine.stats()) addExternal(addons, "능력치", s);
                for (EnhanceSkill s : EnhanceApiEngine.skills()) addExternal(addons, "특수 능력", s);
                for (CostType type : EnhanceApiEngine.costTypes()) {
                    if (type.owner() != this) addons.add("비용 종류 " + type.id() + " ← " + type.owner().getName());
                }
            }
            boolean economyWarn = false;
            if (enhanceReady && getServer().getPluginManager().getPlugin("Vault") != null) {
                CostType money = EnhanceApiEngine.costType("money");
                if (money != null && EnhanceApiEngine.costEnabled(money) && !hasEconomyProvider()) economyWarn = true;
            }
            List<String> captured = capture.snapshot();
            if (addons.isEmpty() && !economyWarn && captured.isEmpty()) {
                log.info("[후속 점검] 서버 시작 완료 — 추가 경고/오류 없음");
                return;
            }
            log.info("-".repeat(WIDTH));
            log.info(" [후속 점검] 서버 시작 완료 직후");
            if (!addons.isEmpty()) {
                log.info(" 애드온 등록 " + addons.size() + "건");
                for (String line : addons) log.info("         · " + line);
            }
            if (economyWarn) {
                log.warning(" Vault 는 있지만 경제 플러그인(Economy 제공자)이 없습니다 — costs.yml 의 money 비용은 동작하지 않습니다");
            }
            if (!captured.isEmpty()) {
                log.warning(" 경고/오류 모음 " + captured.size() + "건 (시작 중 이 플러그인 로거로 출력된 것)");
                int shown = Math.min(30, captured.size());
                for (int i = 0; i < shown; i++) log.warning("         · " + captured.get(i));
                if (captured.size() > shown) log.warning("         · … 외 " + (captured.size() - shown) + "건 (위 로그 참고)");
                printedCaptured = captured.size();
            }
            log.info("-".repeat(WIDTH));
        } finally {
            capture.suppress(false);
        }
    }

    /** 시작 10초 뒤: 비동기로 시작한 것들의 결과 (디스코드 봇 등). 이후 로거 수집을 끝냅니다. */
    private void asyncCheck() {
        if (capture == null) return;
        capture.suppress(true);
        try {
            Logger log = getLogger();
            List<String> captured = capture.snapshot();
            List<String> fresh = captured.subList(Math.min(printedCaptured, captured.size()), captured.size());
            if (botExpected || !fresh.isEmpty()) {
                log.info(" [비동기 시작 결과] 시작 10초 후");
                if (botExpected) {
                    if (capture.discordReady) log.info("         · 디스코드 봇: 연결됨");
                    else log.warning("         · 디스코드 봇: 아직 연결되지 않았습니다 "
                            + "(토큰 / guild-id / 서버의 Discord 접속 / Message Content Intent 설정을 확인하세요)");
                }
                for (String line : fresh) log.warning("         · " + line);
            }
            getLogger().removeHandler(capture);
        } finally {
            capture.suppress(false);
        }
    }

    private void sendReportTo(CommandSender sender) {
        sender.sendMessage(Component.text("Darkforest 시작 보고서", NamedTextColor.GOLD));
        for (ModuleStatus s : statuses) {
            NamedTextColor color = switch (s.state()) {
                case OK -> NamedTextColor.GREEN;
                case OFF -> NamedTextColor.GRAY;
                case WARN -> NamedTextColor.YELLOW;
                case FAIL -> NamedTextColor.RED;
                case SKIP -> NamedTextColor.DARK_GRAY;
            };
            sender.sendMessage(Component.text(label(s.state()) + " ", color)
                    .append(Component.text(s.module() + " — " + s.summary(), NamedTextColor.WHITE)));
            for (String line : s.lines()) {
                sender.sendMessage(Component.text("    · " + line, NamedTextColor.GRAY));
            }
        }
        sender.sendMessage(Component.text("자세한 오류(스택트레이스)는 서버 콘솔/로그를 확인하세요.", NamedTextColor.DARK_GRAY));
    }

    private void installRootCommand(PluginCommand df, DarkforestCommand root) {
        CommandExecutor executor = (sender, command, label, args) -> {
            if (args.length > 0 && args[0].equalsIgnoreCase("status")) {
                if (!sender.hasPermission("darkforest.admin")) {
                    sender.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
                } else {
                    sendReportTo(sender);
                }
                return true;
            }
            if (root == null) {
                sender.sendMessage(Component.text("일부 모듈이 시작되지 않았습니다. /darkforest status 를 확인하세요.", NamedTextColor.RED));
                return true;
            }
            return root.onCommand(sender, command, label, args);
        };
        df.setExecutor(executor);
        df.setTabCompleter((sender, command, alias, args) -> {
            List<String> base = root == null ? null : root.onTabComplete(sender, command, alias, args);
            List<String> out = base == null ? new ArrayList<>() : new ArrayList<>(base);
            if (args.length == 1 && sender.hasPermission("darkforest.admin")
                    && "status".startsWith(args[0].toLowerCase(Locale.ROOT)) && !out.contains("status")) {
                out.add("status");
            }
            return out;
        });
    }

    // ------------------------------------------------------------ 보조 메서드
    private static String label(ModuleState state) {
        return switch (state) {
            case OK -> "[ OK ]";
            case OFF -> "[ OFF]";
            case WARN -> "[WARN]";
            case FAIL -> "[FAIL]";
            case SKIP -> "[SKIP]";
        };
    }

    private String onOff(String path) {
        return getConfig().getBoolean(path, true) ? "켜짐" : "꺼짐";
    }

    /** @return {켜진 효과 수, 전체 수, 문제(대상 그룹 없음) 수} */
    private static int[] inspect(String label, String section, Collection<? extends EnhanceEffect> effects,
                                 List<String> lines) {
        int on = 0;
        int problems = 0;
        for (EnhanceEffect e : effects) {
            if (!e.enabled()) {
                lines.add(label + " 비활성: " + e.id() + " (config.yml registry." + section + "." + e.id() + ")");
                continue;
            }
            on++;
            if (e.groups().isEmpty()) {
                problems++;
                lines.add(label + " 대상 없음: " + e.id() + " — enhance/" + e.folder() + "/" + e.id()
                        + ".yml 의 targets 를 확인하세요 (아무 장비에도 적용되지 않음)");
            }
        }
        return new int[]{on, effects.size(), problems};
    }

    private void addExternal(List<String> out, String kind, EnhanceEffect effect) {
        if (effect.owner() != this) {
            out.add(kind + " " + effect.id() + " ← " + effect.owner().getName()
                    + (effect.enabled() ? "" : " (비활성)"));
        }
    }


    private List<String> supportedVersions() {
        String prefix = "META-INF/darkforest/adapters/";
        List<String> versions = new ArrayList<>();
        try (JarFile jar = new JarFile(getFile())) {
            jar.stream().map(JarEntry::getName)
                    .filter(name -> name.startsWith(prefix) && name.endsWith(".properties"))
                    .forEach(name -> versions.add(name.substring(prefix.length(), name.length() - ".properties".length())));
        } catch (IOException | RuntimeException ignored) {
            // 목록을 못 만들어도 원래 오류 메시지는 그대로 보여줍니다.
        }
        Collections.sort(versions);
        return versions;
    }

    private static boolean hasEconomyProvider() {
        try {
            Class<?> economy = Class.forName("net.milkbowl.vault.economy.Economy");
            return Bukkit.getServicesManager().getRegistration(economy) != null;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    private static boolean isClassMissing(String name) {
        try {
            Class.forName(name, false, Darkforest.class.getClassLoader());
            return false;
        } catch (ClassNotFoundException | LinkageError e) {
            return true;
        }
    }

    private static String summary(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String text = error.getClass().getSimpleName() + ": " + error.getMessage();
        if (root != error) text += " (원인: " + root.getClass().getSimpleName() + ": " + root.getMessage() + ")";
        return text;
    }

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            getLogger().log(Level.WARNING, TAG + "종료 정리 실패 (" + what + ")", e);
        }
    }
}
