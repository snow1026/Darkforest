package io.github.lumpq.darkforest.bootstrap;

import io.github.lumpq.darkforest.core.command.DarkforestCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code /darkforest}에 {@code status}를 더합니다. 일부 모듈이 시작되지 않았어도 status 는 동작합니다. */
record RootCommand(StartupReport report, DarkforestCommand delegate) implements TabExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("status")) {
            if (sender.hasPermission("darkforest.admin")) report.send(sender);
            else sender.sendMessage(Component.text("권한이 없습니다.", NamedTextColor.RED));
            return true;
        }
        if (delegate == null) {
            sender.sendMessage(Component.text("일부 모듈이 시작되지 않았습니다. /darkforest status 를 확인하세요.", NamedTextColor.RED));
            return true;
        }
        return delegate.onCommand(sender, command, label, args);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NotNull [] args) {
        List<String> base = delegate == null ? null : delegate.onTabComplete(sender, command, label, args);
        List<String> out = base == null ? new ArrayList<>() : new ArrayList<>(base);
        if (args.length == 1 && sender.hasPermission("darkforest.admin")
                && "status".startsWith(args[0].toLowerCase(Locale.ROOT))) out.add("status");
        return out;
    }
}
