package io.github.lumpq.darkforest.game.ender;

import io.github.lumpq.darkforest.Darkforest;
import io.github.lumpq.darkforest.command.SettingsCommand;
import io.github.lumpq.darkforest.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /darkforest end ...
 *   status   엔드 개방 상태 / 다음 개방 / 폐쇄 예정까지 남은 시간
 *   open     일정/드래곤 폐쇄를 무시하고 엔드를 강제 개방
 *   reopen   드래곤 처치로 인한 엔드 폐쇄 해제
 */
public final class EndCommand {
    private static final List<String> SUBS = List.of("status", "open", "reopen", "settings");

    private final Darkforest plugin;

    public EndCommand(Darkforest plugin) {
        this.plugin = plugin;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "settings" -> SettingsCommand.handle(sender, "end", Arrays.copyOfRange(args, 1, args.length));
            case "status" -> status(sender);
            case "open" -> {
                if (!sender.hasPermission("darkforest.admin") && !sender.hasPermission("darkforest.end.admin")
                        && !sender.hasPermission("enderedit.admin")) {
                    msg(sender, "권한이 없습니다.", NamedTextColor.RED);
                    return;
                }
                plugin.access.openUntilNextSchedule();
                msg(sender, "엔드를 강제로 개방했습니다. 다음 정기 개방 시각까지 유지됩니다.", NamedTextColor.GREEN);
            }
            case "reopen" -> {
                if (!sender.hasPermission("darkforest.admin") && !sender.hasPermission("darkforest.end.admin")
                        && !sender.hasPermission("enderedit.admin")) {
                    msg(sender, "권한이 없습니다.", NamedTextColor.RED);
                    return;
                }
                plugin.access.clearDragonClosed();
                msg(sender, "드래곤 처치로 인한 엔드 폐쇄를 해제했습니다.", NamedTextColor.GREEN);
            }
            default -> msg(sender, usage(label), NamedTextColor.GRAY);
        }
    }

    private void status(CommandSender sender) {
        String st = switch (plugin.access.state()) {
            case OPEN -> "열림";
            case SCHEDULE_CLOSED -> "닫힘 (개방 시간 아님)";
            case DRAGON_CLOSED -> "닫힘 (드래곤 처치)";
        };
        msg(sender, "엔드 상태: " + st + " / 다음 개방: " + plugin.access.nextOpeningText(), NamedTextColor.YELLOW);
        long at = plugin.access.closeAtMillis();
        if (at > 0) {
            long left = Math.max(0, (at - System.currentTimeMillis()) / 1000);
            msg(sender, "폐쇄 예정까지: " + left + "초", NamedTextColor.GRAY);
        }
    }

    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[0].equalsIgnoreCase("settings")) {
            return SettingsCommand.complete(sender, "end", Arrays.copyOfRange(args, 1, args.length));
        }
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
        }
        return out;
    }

    private static String usage(String label) {
        String prefix = label.equalsIgnoreCase("darkforest") || label.equalsIgnoreCase("df")
                ? "/" + label + " end" : "/" + label;
        return "사용법: " + prefix + " <" + String.join("|", SUBS) + ">";
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        TextUtil.send(sender, Component.text(text, color));
    }
}
