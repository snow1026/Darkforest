package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.Commands;

/** /darkforest start, stop */
public final class GameCommand {
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;

    public GameCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.settings = settings;
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        root.sub("start", sub -> sub.description("팀 게임을 시작하고 가문들을 산개").permission(Access.GAME).executes(ctx -> {
            Reply.info(ctx.sender(), "가문을 산개할 위치를 찾는 중입니다.");
            darkforest.gameService().start().thenAccept(result -> Scheduler.runFor(darkforest.plugin(), ctx.sender(),
                    () -> Reply.result(ctx.sender(), result.ok(), result.message())));
        }));
        root.sub("game", node -> node.description("팀 게임 관리").permission(Access.SETTINGS)
                .sub("settings", sub -> settings.build(sub, "game", Access.SETTINGS)));
        root.sub("result", sub -> sub.aliases("결과").description("지난 게임의 결과").playerOnly().executes(ctx -> darkforest.gameService().victory().open(ctx.player())));
        Argument<String> reason = Arguments.greedy("이유").optional(sender -> "");
        root.sub("pause", sub -> sub.aliases("일시정지").description("팀 게임을 잠시 멈춤").permission(Access.GAME).argument(reason).executes(ctx -> {
            var result = darkforest.gameService().pause(ctx.get(reason));
            Reply.result(ctx.sender(), result.ok(), result.message());
        }));
        root.sub("resume", sub -> sub.aliases("재개").description("멈춘 팀 게임을 다시 시작").permission(Access.GAME).executes(ctx -> {
            var result = darkforest.gameService().resume();
            Reply.result(ctx.sender(), result.ok(), result.message());
        }));
        root.sub("stop", sub -> sub.description("팀 게임을 끝냄").permission(Access.GAME).executes(ctx -> {
            var result = darkforest.gameService().stop();
            Reply.result(ctx.sender(), result.ok(), result.message());
        }));
    }
}
