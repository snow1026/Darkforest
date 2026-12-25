package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyData;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.utils.messages.MessageRequest;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;

/** Owns the JDA connection and exposes Discord feature services to the auth system. */
@SuppressWarnings("unused")
public final class DiscordBot {
    private final JavaPlugin plugin;
    private final AuthSettings settings;
    private final FamilyDiscordSync familyDiscordSync;
    private final EvaluationService evaluationService;
    private final DiscordMemberService memberService;
    private final DiscordEventListener eventListener;
    private volatile JDA jda;
    private volatile boolean closed;

    public DiscordBot(DarkforestImpl darkforest, AuthService auth, AuthSettings settings) {
        this.plugin = darkforest.plugin();
        this.settings = settings;
        DiscordPermissionPolicy permissions = new DiscordPermissionPolicy(settings);
        familyDiscordSync = new FamilyDiscordSync(darkforest, auth, this::guild, () -> closed);
        evaluationService = new EvaluationService(darkforest, auth, settings, this::guild, permissions::isAdmin);
        DiscordCommandRouter commandRouter = new DiscordCommandRouter(darkforest, settings, plugin.getConfig().getConfigurationSection("family.discord.commands"), this::async, permissions::isAdmin);
        memberService = new DiscordMemberService(darkforest, auth, settings, this::guild);
        DiscordAuthCommands authCommands = new DiscordAuthCommands(darkforest, auth, settings, permissions, memberService);
        DiscordCommandRegistrar commandRegistrar = new DiscordCommandRegistrar(darkforest, settings, commandRouter);
        eventListener = new DiscordEventListener(settings, commandRegistrar, authCommands, commandRouter, evaluationService);
    }

    /** 비동기 스레드에서 호출 */
    public void start() {
        try {
            // 입력값이 그대로 @everyone 등을 호출하지 못하도록 멘션 차단
            MessageRequest.setDefaultMentions(EnumSet.noneOf(Message.MentionType.class));
            EnumSet<GatewayIntent> intents = EnumSet.noneOf(GatewayIntent.class);
            if (!settings.slash()) {
                intents.add(GatewayIntent.GUILD_MESSAGES);
                intents.add(GatewayIntent.MESSAGE_CONTENT);   // 개발자 포털에서도 켜야 함
            }
            JDA built = JDABuilder.createLight(settings.token(), intents)
                    .addEventListeners(eventListener)
                    .build();
            jda = built;
            if (closed) built.shutdownNow();
        } catch (Exception e) {
            plugin.getLogger().severe("디스코드 봇 시작 실패 (토큰을 확인하세요): " + e.getMessage());
        }
    }

    public void shutdown() {
        closed = true;
        JDA current = jda;
        if (current == null) return;
        current.shutdownNow();
    }

    public CompletableFuture<String> startEvaluation() {
        return evaluationService.startEvaluation();
    }

    public CompletableFuture<String> cancelEvaluation() {
        return evaluationService.cancelEvaluation();
    }

    public void syncFamily(FamilyData family, String joinedUserName) {
        familyDiscordSync.sync(family, joinedUserName);
    }

    public void sendFamily(FamilyData family, String message) {
        familyDiscordSync.send(family, message);
    }

    public void removeFamily(FamilyData family) {
        familyDiscordSync.remove(family);
    }

    private void async(Runnable task) {
        if (plugin.isEnabled()) Scheduler.runAsync(plugin, task);
    }

    public String applyMember(AuthUser user) {
        return memberService.applyMember(user);
    }

    public void restoreMember(AuthUser user) {
        memberService.restoreMember(user);
    }

    public void announce(AuthUser user) {
        memberService.announce(user, null);
    }

    public void announce(AuthUser user, MessageChannel fallback) {
        memberService.announce(user, fallback);
    }

    public boolean connected() {
        JDA current = jda;
        return current != null && current.getStatus() == JDA.Status.CONNECTED;
    }

    private Guild guild() {
        JDA current = jda;
        return current == null ? null : current.getGuildById(settings.guildId());
    }

}
