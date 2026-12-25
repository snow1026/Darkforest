package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.family.FamilyService;
import io.github.lumpq.darkforest.core.platform.PlatformBridge;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Mini;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * 인증 시스템의 중심. 디스코드 명령어와 게임 명령어가 모두 여기를 거칩니다.
 * register/delete/block 등은 파일·네트워크 작업이 있으므로 비동기 스레드에서 호출하세요.
 */
public final class AuthService {
    private static final Pattern MINECRAFT_NAME = Pattern.compile("^[A-Za-z0-9_]{1,16}$");
    /** 어떤 username-pattern 을 쓰더라도 파일 이름에 넣을 수 없는 문자 */
    private static final Pattern UNSAFE_FILE = Pattern.compile("[\\\\/:*?\"<>|.\\s\\p{Cntrl}]|^(?i:con|prn|aux|nul|com\\d|lpt\\d)$");

    public record Result(boolean ok, String message, AuthUser user) {
        static Result fail(String message) {
            return new Result(false, message, null);
        }
    }

    /** 등록을 요청한 사람. 게임/콘솔에서 요청하면 discordId 가 빈 문자열입니다. */
    public record Requester(String discordId, String discordName, String discordNickname, boolean admin, String label) {
        public static Requester ingame(String name) {
            return new Requester("", "", null, true, name);
        }
    }

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final AuthStore store;
    private volatile AuthSettings settings;
    private volatile DiscordBot bot;

    public AuthService(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.store = new AuthStore(plugin.getDataFolder(), plugin.getLogger());
    }

    public AuthSettings settings() {
        return settings;
    }

    public AuthStore store() {
        return store;
    }

    public CompletableFuture<String> startEvaluation() {
        AuthSettings currentSettings = settings;
        if (currentSettings == null || !currentSettings.enabled()) {
            return CompletableFuture.completedFuture("인증 시스템이 비활성화되어 있습니다.");
        }
        if (!currentSettings.evaluation().enabled()) {
            return CompletableFuture.completedFuture("유저 평가 기능이 비활성화되어 있습니다.");
        }
        DiscordBot currentBot = bot;
        if (currentBot == null) {
            return CompletableFuture.completedFuture("Discord 봇이 준비되지 않았습니다. 토큰과 서버 ID를 확인하세요.");
        }
        return currentBot.startEvaluation();
    }

    public CompletableFuture<String> cancelEvaluation() {
        DiscordBot currentBot = bot;
        if (currentBot == null) {
            return CompletableFuture.completedFuture("Discord 봇이 준비되지 않았습니다.");
        }
        return currentBot.cancelEvaluation();
    }

    public void syncFamilyDiscord(FamilyData family, String joinedUserName) {
        DiscordBot currentBot = bot;
        if (currentBot != null) currentBot.syncFamily(family, joinedUserName);
    }

    public void sendFamilyDiscord(FamilyData family, String message) {
        DiscordBot currentBot = bot;
        if (currentBot != null) currentBot.sendFamily(family, message);
    }

    /** 로그 채널(auth.discord.log-channel-id)로 보냄. 설정하지 않았으면 무시 */
    public void sendLog(String message) {
        DiscordBot currentBot = bot;
        if (currentBot != null && !message.isBlank()) currentBot.sendLog(message);
    }

    /** 가문 채널의 현황판을 올리거나 고침. done 에는 메시지 ID, 실패하면 null */
    public void postBoard(FamilyData family, String lastChannel, String messageId, String title, String text, java.util.function.Consumer<String> done) {
        DiscordBot currentBot = bot;
        if (currentBot == null) done.accept(null);
        else currentBot.council().board(family, lastChannel, messageId, title, text, done);
    }

    public void postVote(io.github.lumpq.darkforest.core.council.Vote vote, java.util.function.BiConsumer<String, String> saved) {
        DiscordBot currentBot = bot;
        if (currentBot != null && currentBot.connected()) currentBot.council().vote(vote, vote.messageId(), saved);
        else saved.accept(null, null);
    }

    /** @param announce 결과를 채널에 새 글로도 알릴지 */
    public void closeVote(io.github.lumpq.darkforest.core.council.Vote vote, String outcome, String summary, boolean announce) {
        DiscordBot currentBot = bot;
        if (currentBot != null && currentBot.connected()) currentBot.council().close(vote, vote.messageId(), outcome, summary, announce);
    }

    /** 관리자만 보는 채널(config.yml admin.discord)로 보냄 */
    public void sendAdmin(String message) {
        DiscordBot currentBot = bot;
        if (currentBot != null && !message.isBlank()) currentBot.sendAdmin(message);
    }

    public void removeFamilyDiscord(FamilyData family) {
        DiscordBot currentBot = bot;
        if (currentBot != null) currentBot.removeFamily(family);
    }

    public String displayName(AuthUser user) {
        FamilyService families = darkforest.familyService();
        return families == null ? Mini.escape(user.userName()) : families.displayName(user.userName());
    }

    // ------------------------------------------------------------ 시작 / 리로드 / 종료
    public void start() {
        settings = AuthSettings.load(plugin.getConfig());
        store.load();
        if (!settings.enabled()) return;

        if (!Bukkit.getOnlineMode()) {
            plugin.getLogger().warning("online-mode=false 환경입니다. 마인크래프트 이름만으로 Discord 사용자와 계정 소유권을 확인할 수 없으므로 등록 이름 사칭 위험이 있습니다.");
        }

        List<AuthUser> users = store.all();
        if (!users.isEmpty()) {
            Scheduler.runGlobal(plugin, () -> users.forEach(this::addToWhitelistNow));
        }

        if (settings.token().isEmpty() || settings.guildId().isEmpty()) {
            plugin.getLogger().warning("auth.discord.token / guild-id 가 비어 있어 디스코드 봇을 켜지 않습니다. " + "미등록 플레이어는 접속할 수 없습니다. (콘솔: darkforest auth register <마크닉네임> <userName>)");
            return;
        }
        DiscordBot next = new DiscordBot(darkforest, this, settings);
        bot = next;
        Scheduler.runAsync(plugin, next::start);
    }

    public void reload() {
        Scheduler.runGlobal(plugin, () -> {
            shutdown();
            start();
            if (settings.enabled()) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    Scheduler.runEntity(plugin, player, () -> {
                        if (isDenied(player.getUniqueId())) DarkforestImpl.get().platform().kick(player, kickMessage(player.getName()));
                    });
                }
            }
        });
    }

    public void shutdown() {
        DiscordBot old = bot;
        bot = null;
        if (old != null) old.shutdown();
    }

    /** Discord 봇이 연결되어 메시지를 보낼 수 있는지 */
    public boolean botConnected() {
        DiscordBot current = bot;
        return current != null && current.connected();
    }

    /** 토큰과 서버 ID를 넣고 인증을 켰는지 */
    public boolean discordConfigured() {
        AuthSettings current = settings;
        return current != null && current.enabled() && !current.token().isEmpty() && !current.guildId().isEmpty();
    }

    /** 규칙 채널에 씀. 봇이 없거나 연결되지 않았으면 예외로 완료 */
    public CompletableFuture<DiscordRules.Posted> publishRules(DiscordRules.Post post) {
        DiscordBot current = bot;
        if (current == null || !current.connected()) return CompletableFuture.failedFuture(new IllegalStateException("Discord 봇이 연결되어 있지 않습니다. players.yml 의 auth.discord 를 확인하세요."));
        return current.publishRules(post);
    }

    /** 봇을 시작했지만 아직 Discord에 연결되지 않았으면 true */
    public boolean botDisconnected() {
        DiscordBot current = bot;
        return current != null && !current.connected();
    }

    // ------------------------------------------------------------ 접속 판정
    public boolean isDenied(UUID uuid) {
        AuthSettings s = settings;
        if (!s.enabled()) return false;
        if (store.byUuid(uuid) != null) return false;
        if (s.bypassOps()) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
            return !offline.isOp();
        }
        return true;
    }

    public String kickMessage(String minecraftName) {
        return settings.message("kick").replace("{minecraft}", Mini.escape(minecraftName));
    }

    // ------------------------------------------------------------ 등록
    public Result register(Requester requester, String minecraftName, String userName) {
        AuthSettings s = settings;
        if (!store.registrationOpen()) return Result.fail(s.message("stopped"));  // 정지 중에는 관리자도 등록 불가
        if (!MINECRAFT_NAME.matcher(minecraftName).matches()) return Result.fail(s.message("invalid-minecraft"));

        UUID uuid;
        String realName = minecraftName;
        boolean online = switch (s.uuidMode()) {
            case "online" -> true;
            case "offline" -> false;
            default -> Bukkit.getServer().getOnlineMode();
        };
        if (online) {
            try {
                PlatformBridge.Account account = darkforest.platform().findAccount(minecraftName).join();
                if (account == null) return Result.fail(s.message("invalid-minecraft"));
                uuid = account.id();
                realName = account.name();
            } catch (RuntimeException e) {
                plugin.getLogger().warning("마인크래프트 프로필 조회 실패: " + e.getMessage());
                return Result.fail(s.message("error"));
            }
        } else {
            uuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + minecraftName).getBytes(StandardCharsets.UTF_8));
        }

        String name = s.useUserName() ? userName : realName;
        if (name == null || UNSAFE_FILE.matcher(name).find()
                || (s.useUserName() && !s.userNamePattern().matcher(name).matches())) {
            return Result.fail(s.message("invalid-username"));
        }

        AuthUser user;
        synchronized (store) {   // 중복 검사와 저장을 한 번에
            if (store.isBlocked(requester.discordId(), uuid.toString(), realName, name)) {
                return Result.fail(s.message("blocked"));
            }
            if (store.byUuid(uuid) != null) return Result.fail(s.message("minecraft-taken"));
            if (store.byName(name) != null || (!name.equalsIgnoreCase(realName) && store.minecraftNameTaken(name))) {
                return Result.fail(s.message("username-taken"));
            }
            if (s.discordRegistrationLimitReached(store.countByDiscord(requester.discordId()), requester.admin())) {
                return Result.fail(s.message("discord-limit"));
            }
            // 게임에서 대신 등록한 경우에는 디스코드 정보가 없음
            user = new AuthUser(uuid.toString(), realName, name,
                    requester.discordId(), requester.discordName(), requester.discordNickname(),
                    OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                    requester.label());
            try {
                store.save(user);
            } catch (Exception e) {
                plugin.getLogger().warning("등록 저장 실패: " + e.getMessage());
                return Result.fail(s.message("error"));
            }
        }

        addToWhitelist(user);

        String message = fill(s.message("registered"), user);
        DiscordBot current = bot;
        if (current != null) {
            String warning = current.applyMember(user);
            if (warning != null) message += "\n" + warning;
        }
        return new Result(true, message, user);
    }

    /** 게임/콘솔에서 등록했을 때 디스코드 로그 채널에 알림 */
    public void announce(AuthUser user) {
        DiscordBot current = bot;
        if (current != null) current.announce(user, null);
    }

    // ------------------------------------------------------------ 관리
    public Result delete(String userName) {
        try {
            AuthUser user = store.delete(userName);
            if (user == null) return Result.fail(settings.message("not-found"));
            afterDelete(user);
            return new Result(true, fill(settings.message("deleted"), user), user);
        } catch (Exception e) {
            return error(e);
        }
    }

    public Result block(String userName) {
        if (userName == null || userName.isBlank()) return Result.fail(settings.message("invalid-username"));
        try {
            AuthUser removed;
            synchronized (store) {
                store.block(userName);
                removed = store.delete(userName);
            }
            if (removed != null) afterDelete(removed);
            return new Result(true, settings.message("blocked-done").replace("{username}", userName), removed);
        } catch (Exception e) {
            return error(e);
        }
    }

    public Result unblock(String userName) {
        try {
            if (!store.unblock(userName)) return Result.fail(settings.message("not-found"));
            return new Result(true, settings.message("unblocked").replace("{username}", userName), null);
        } catch (Exception e) {
            return error(e);
        }
    }

    public Result setRegistrationOpen(boolean open) {
        try {
            store.setRegistrationOpen(open);
            return new Result(true, settings.message(open ? "started" : "stop-done"), null);
        } catch (Exception e) {
            return error(e);
        }
    }

    public static String fill(String template, AuthUser user) {
        return template
                .replace("{username}", user.userName())
                .replace("{minecraft}", user.minecraftName())
                .replace("{uuid}", user.uuid().toLowerCase(Locale.ROOT));
    }

    private void afterDelete(AuthUser user) {
        FamilyService families = darkforest.familyService();
        if (families != null) families.removeIdentity(user.userName());
        DiscordBot current = bot;
        if (current != null) current.restoreMember(user);
        if (!plugin.isEnabled()) return;
        Scheduler.runGlobal(plugin, () -> {
            try {
                Bukkit.getOfflinePlayer(user.uniqueId()).setWhitelisted(false);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("화이트리스트 해제 실패 (" + user.minecraftName() + "): " + e.getMessage());
            }
            Player player = Bukkit.getPlayer(user.uniqueId());
            // bypass-ops 로 접속 가능한 OP 는 내보내지 않음
            if (player != null && isDenied(player.getUniqueId())) {
                Scheduler.runEntity(plugin, player, () -> DarkforestImpl.get().platform().kick(player, kickMessage(user.minecraftName())));
            }
        });
    }

    private void addToWhitelist(AuthUser user) {
        Scheduler.runGlobal(plugin, () -> addToWhitelistNow(user));
    }

    private void addToWhitelistNow(AuthUser user) {
        try {
            Bukkit.getOfflinePlayer(user.uniqueId()).setWhitelisted(true);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("화이트리스트 등록 실패 (" + user.minecraftName() + "): " + e.getMessage());
        }
    }

    private Result error(Exception e) {
        plugin.getLogger().warning("인증 처리 실패: " + e.getMessage());
        return Result.fail(settings.message("error"));
    }
}
