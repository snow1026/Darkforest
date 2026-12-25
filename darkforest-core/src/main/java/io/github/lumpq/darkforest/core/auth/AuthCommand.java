package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.Targets;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Supplier;

/** /darkforest auth: 등록 사용자 관리. 한글 하위 명령어도 사용할 수 있음 */
public final class AuthCommand {
    private final JavaPlugin plugin;
    private final AuthService auth;

    public AuthCommand(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
        this.auth = darkforest.auth();
    }

    public void build(Commands root) {
        Argument<String> minecraftName = Arguments.string("마크닉네임");
        Argument<String> newName = Arguments.string("userName").optional();
        Argument<List<String>> users = Targets.names("userName", player -> {
            AuthUser user = auth.store().byUuid(player.getUniqueId());
            return user == null ? null : user.userName();
        }, () -> auth.store().all().stream().map(AuthUser::userName).toList());
        Argument<String> blocked = Arguments.string("userName").suggests(ctx -> auth.store().blockedNames());

        root.sub("auth", node -> node.description("디스코드 인증 관리").permission(Access.VIEW)
                .sub("register", sub -> sub.permission(Access.GAME).aliases("등록").description("사용자 등록").argument(minecraftName).argument(newName).executes(ctx -> {
                    String minecraft = ctx.get(minecraftName);
                    String name = ctx.get(newName);
                    if (auth.settings().useUserName() && name == null) throw new CommandException("userName 을 입력하세요.");
                    String by = ctx.sender().getName();
                    run(ctx.sender(), () -> {
                        AuthService.Result result = auth.register(AuthService.Requester.ingame(by), minecraft, name == null ? minecraft : name);
                        if (result.ok()) auth.announce(result.user());
                        return result;
                    });
                }))
                .sub("delete", sub -> sub.permission(Access.GAME).aliases("삭제", "등록삭제").description("등록 삭제").argument(users)
                        .executes(ctx -> ctx.get(users).forEach(name -> run(ctx.sender(), () -> auth.delete(name)))))
                .sub("block", sub -> sub.permission(Access.GAME).aliases("차단", "등록차단").description("삭제하고 다시 등록하지 못하게 차단").argument(users)
                        .executes(ctx -> ctx.get(users).forEach(name -> run(ctx.sender(), () -> auth.block(name)))))
                .sub("unblock", sub -> sub.permission(Access.GAME).aliases("차단해제").description("차단 해제").argument(blocked)
                        .executes(ctx -> run(ctx.sender(), () -> auth.unblock(ctx.get(blocked)))))
                .sub("start", sub -> sub.permission(Access.GAME).aliases("시작", "등록시작").description("등록 받기")
                        .executes(ctx -> run(ctx.sender(), () -> auth.setRegistrationOpen(true))))
                .sub("stop", sub -> sub.permission(Access.GAME).aliases("정지", "등록정지").description("등록 정지")
                        .executes(ctx -> run(ctx.sender(), () -> auth.setRegistrationOpen(false))))
                .sub("list", sub -> sub.aliases("목록").description("등록과 차단 목록").executes(ctx -> list(ctx.sender())))
                .sub("info", sub -> sub.aliases("정보").description("등록 정보").argument(users).executes(ctx -> ctx.get(users).forEach(name -> info(ctx.sender(), name)))));
    }

    private void list(CommandSender sender) {
        List<AuthUser> users = auth.store().all();
        Reply.title(sender, "등록 " + users.size() + "명 (등록 " + (auth.store().registrationOpen() ? "가능" : "정지") + " 상태)");
        if (!users.isEmpty()) Reply.info(sender, String.join(", ", users.stream().map(AuthUser::userName).toList()));
        List<String> blocked = auth.store().blockedNames();
        if (!blocked.isEmpty()) Reply.fail(sender, "차단: " + String.join(", ", blocked));
    }

    private void info(CommandSender sender, String name) {
        AuthUser user = auth.store().byName(name);
        if (user == null) throw new CommandException(auth.settings().message("not-found"));
        Reply.title(sender, "userName: " + user.userName());
        Reply.info(sender, "마인크래프트: " + user.minecraftName() + " (" + user.uuid() + ")");
        Reply.info(sender, "디스코드: " + (user.discordId().isEmpty() ? "(없음)" : user.discordName() + " (" + user.discordId() + ")"));
        Reply.info(sender, "등록: " + user.registeredAt() + " / " + user.registeredBy());
    }

    private void run(CommandSender sender, Supplier<AuthService.Result> work) {
        Scheduler.runAsync(plugin, () -> {
            AuthService.Result result = work.get();
            Scheduler.runFor(plugin, sender, () -> Reply.result(sender, result.ok(), result.message()));
        });
    }
}
