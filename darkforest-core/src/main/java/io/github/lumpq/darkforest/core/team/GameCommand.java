package io.github.lumpq.darkforest.core.team;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.command.SettingsCommand;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Commands;

/** /darkforest start, stop */
public final class GameCommand {
    private static final String ADMIN = "darkforest.admin";
    private final DarkforestImpl darkforest;
    private final SettingsCommand settings;

    public GameCommand(DarkforestImpl darkforest, SettingsCommand settings) {
        this.settings = settings;
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        root.sub("start", sub -> sub.description("팀 게임을 시작하고 가문들을 산개").permission(ADMIN).executes(ctx -> {
            Reply.info(ctx.sender(), "가문을 산개할 위치를 찾는 중입니다.");
            darkforest.gameService().start().thenAccept(result -> Scheduler.runFor(darkforest.plugin(), ctx.sender(),
                    () -> Reply.result(ctx.sender(), result.ok(), result.message())));
        }));
        root.sub("game", node -> node.description("팀 게임 관리").permission(ADMIN)
                .sub("settings", sub -> settings.build(sub, "game", ADMIN)));
        root.sub("stop", sub -> sub.description("팀 게임을 끝냄").permission(ADMIN).executes(ctx -> {
            var result = darkforest.gameService().stop();
            Reply.result(ctx.sender(), result.ok(), result.message());
        }));
    }
}
