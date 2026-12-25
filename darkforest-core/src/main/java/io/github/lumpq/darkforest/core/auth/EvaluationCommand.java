package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;

public final class EvaluationCommand {
    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;

    public EvaluationCommand(DarkforestImpl darkforest) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
    }

    public void handle(CommandSender sender, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("darkforest.admin")) {
            msg(sender, "권한이 없습니다.", NamedTextColor.RED);
            return;
        }
        if (args.length != 1 || !(args[0].equalsIgnoreCase("start") || args[0].equalsIgnoreCase("cancel"))) {
            msg(sender, "사용법: /" + label + " evaluation <start|cancel>", NamedTextColor.GRAY);
            return;
        }
        if (darkforest.auth() == null) {
            msg(sender, "인증 시스템을 사용할 수 없습니다.", NamedTextColor.RED);
            return;
        }
        boolean cancel = args[0].equalsIgnoreCase("cancel");
        msg(sender, cancel ? "유저 평가 취소를 요청했습니다." : "유저 평가 시작을 요청했습니다.", NamedTextColor.YELLOW);
        var operation = cancel ? darkforest.auth().cancelEvaluation() : darkforest.auth().startEvaluation();
        operation.whenComplete((result, error) -> Scheduler.runGlobal(plugin, () ->
                msg(sender, error == null ? result : "평가 시작 실패: " + error.getMessage(),
                        error == null ? NamedTextColor.GREEN : NamedTextColor.RED)));
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if ((!sender.isOp() && !sender.hasPermission("darkforest.admin")) || args.length != 1) return List.of();
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return List.of("start", "cancel").stream().filter(action -> action.startsWith(prefix)).toList();
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }
}