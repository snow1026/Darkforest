package io.github.lumpq.darkforest.core.rules;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Argument;
import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import io.github.lumpq.snowlib.command.Commands;

/** /darkforest rules: 규칙 보기와 보내기 */
public final class RuleCommand {
    private final DarkforestImpl darkforest;

    public RuleCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
    }

    public void build(Commands root) {
        RuleService rules = darkforest.rules();
        if (rules == null) return;
        Argument<String> section = Arguments.string("항목").suggests(ctx -> rules.names());
        Argument<String> target = Arguments.choice("대상", "discord", "game", "all").optional(sender -> "all");
        root.sub("rules", node -> node.aliases("규칙").description("게임 규칙 보기").executes(ctx -> rules.index(ctx.sender()))
                .sub("show", sub -> sub.aliases("보기").description("규칙 한 항목. 번호, 이름, all").argument(section).executes(ctx -> {
                    if (!rules.show(ctx.sender(), ctx.get(section))) throw new CommandException("없는 항목입니다. /darkforest rules 로 번호를 확인하세요.");
                }))
                .sub("send", sub -> sub.aliases("보내기").description("규칙을 Discord 규칙 채널이나 게임 안의 모두에게 보냄").permission(Access.GAME).argument(target).executes(ctx -> {
                    String to = ctx.get(target);
                    if (!to.equals("discord")) {
                        rules.broadcast();
                        Reply.ok(ctx.sender(), "접속한 모든 사람에게 규칙을 보냈습니다.");
                    }
                    if (!to.equals("game")) rules.publish().thenAccept(result -> Scheduler.runFor(darkforest.plugin(), ctx.sender(), () -> Reply.result(ctx.sender(), result.ok(), result.message())));
                })));
    }
}
