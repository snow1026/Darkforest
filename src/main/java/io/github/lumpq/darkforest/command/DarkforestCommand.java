package io.github.lumpq.darkforest.command;

import io.github.lumpq.darkforest.Darkforest;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public class DarkforestCommand implements CommandExecutor {
    private final Darkforest plugin;

    public DarkforestCommand(Darkforest plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.access.reload();
                plugin.startTasks();
                sender.sendMessage(Component.text("설정을 다시 불러왔습니다."));
            }
            case "reopen" -> {
                plugin.access.clearDragonClosed();
                sender.sendMessage(Component.text("드래곤 처치로 인한 엔드 폐쇄를 해제했습니다."));
            }
            case "status" -> {
                String st = switch (plugin.access.state()) {
                    case OPEN -> "열림";
                    case SCHEDULE_CLOSED -> "닫힘 (개방 시간 아님)";
                    case DRAGON_CLOSED -> "닫힘 (드래곤 처치)";
                };
                sender.sendMessage(Component.text("엔드 상태: " + st + " / 다음 개방: " + plugin.access.nextOpeningText()));
                long at = plugin.access.closeAtMillis();
                if (at > 0) {
                    long left = Math.max(0, (at - System.currentTimeMillis()) / 1000);
                    sender.sendMessage(Component.text("폐쇄 예정까지: " + left + "초"));
                }
            }
            default -> sender.sendMessage(Component.text("사용법: /" + label + " <reload|status|reopen>"));
        }
        return true;
    }
}
