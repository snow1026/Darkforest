package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.admin.Access;
import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.text.Reply;
import io.github.lumpq.snowlib.command.Commands;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.CompletableFuture;

/** /darkforest evaluation: Discord 유저 평가 시작과 취소 */
public final class EvaluationCommand {
    private final JavaPlugin plugin;
    private final AuthService auth;

    public EvaluationCommand(DarkforestImpl darkforest) {
        this.plugin = darkforest.plugin();
        this.auth = darkforest.auth();
    }

    public void build(Commands root) {
        root.sub("evaluation", node -> node.description("Discord 유저 평가").permission(Access.GAME)
                .sub("start", sub -> sub.description("평가 시작").executes(ctx -> run(ctx.sender(), auth.startEvaluation())))
                .sub("cancel", sub -> sub.description("진행 중인 평가 취소").executes(ctx -> run(ctx.sender(), auth.cancelEvaluation()))));
    }

    private void run(CommandSender sender, CompletableFuture<String> operation) {
        operation.whenComplete((message, error) -> Scheduler.runFor(plugin, sender, () ->
                Reply.result(sender, error == null, error == null ? message : "평가 처리 실패: " + error.getMessage())));
    }
}
