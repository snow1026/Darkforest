package io.github.lumpq.darkforest.core.text;

import io.github.lumpq.snowlib.text.SnowText;
import org.bukkit.command.CommandSender;

/** 명령어 응답입니다. 전달한 문자열은 태그로 해석하지 않고 그대로 표시합니다. */
public final class Reply {
    private Reply() {}

    public static void ok(CommandSender sender, String text) { send(sender, Mini.green(text)); }
    public static void fail(CommandSender sender, String text) { send(sender, Mini.red(text)); }
    public static void info(CommandSender sender, String text) { send(sender, Mini.gray(text)); }
    public static void title(CommandSender sender, String text) { send(sender, Mini.yellow(text)); }
    public static void result(CommandSender sender, boolean ok, String text) { send(sender, ok ? Mini.green(text) : Mini.red(text)); }

    private static void send(CommandSender sender, String mini) { SnowText.of(mini).send(sender); }
}
