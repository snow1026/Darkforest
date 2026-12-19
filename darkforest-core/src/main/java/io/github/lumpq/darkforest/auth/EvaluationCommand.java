package io.github.lumpq.darkforest.auth;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.scheduler.Schedular;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

public final class EvaluationCommand {
    private final Darkforest plugin;

    public EvaluationCommand(Darkforest plugin) {
        this.plugin = plugin;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("darkforest.admin")) {
            msg(sender, "권한이 없습니다.", NamedTextColor.RED);
            return;
        }
        if (args.length != 1 || !args[0].equalsIgnoreCase("start")) {
            msg(sender, "사용법: /" + label + " evaluation start", NamedTextColor.GRAY);
            return;
        }
        if (plugin.auth == null) {
            msg(sender, "인증 시스템을 사용할 수 없습니다.", NamedTextColor.RED);
            return;
        }
        msg(sender, "유저 평가 시작을 요청했습니다.", NamedTextColor.YELLOW);
        plugin.auth.startEvaluation().whenComplete((result, error) -> Schedular.runGlobal(plugin, () ->
                msg(sender, error == null ? result : "평가 시작 실패: " + error.getMessage(),
                        error == null ? NamedTextColor.GREEN : NamedTextColor.RED)));
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if ((!sender.isOp() && !sender.hasPermission("darkforest.admin")) || args.length != 1) return List.of();
        return "start".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("start") : List.of();
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }
}