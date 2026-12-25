package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** 게임/콘솔 관리 명령어: /auth ... 또는 /df auth ... */
public final class AuthCommand {
    private static final List<String> SUBS = List.of("register", "delete", "block", "unblock", "stop", "start", "list", "info");

    private final JavaPlugin plugin;
    private final AuthService auth;

    public AuthCommand(DarkforestImpl darkforest, AuthService auth) {
        this.plugin = darkforest.plugin();
        this.auth = auth;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("darkforest.admin")) {
            msg(sender, "권한이 없습니다.", NamedTextColor.RED);
            return;
        }
        String sub = args.length > 0 ? normalize(args[0]) : "";
        String name = args.length > 1 ? args[1] : null;

        switch (sub) {
            case "register" -> {
                boolean useName = auth.settings().useUserName();
                if (args.length != (useName ? 3 : 2)) {
                    msg(sender, "사용법: /" + label + " register <minecraftName>" + (useName ? " <userName>" : ""),
                            NamedTextColor.GRAY);
                    return;
                }
                String userName = useName ? args[2] : args[1];
                String by = sender.getName();
                run(sender, () -> {
                    var result = auth.register(AuthService.Requester.ingame(by), args[1], userName);
                    if (result.ok()) auth.announce(result.user());
                    return result;
                });
            }
            case "delete", "block", "unblock" -> {
                if (args.length != 2) {
                    msg(sender, "사용법: /" + label + " " + sub + " <userName>", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> switch (sub) {
                    case "delete" -> auth.delete(name);
                    case "block" -> auth.block(name);
                    default -> auth.unblock(name);
                });
            }
            case "stop" -> run(sender, () -> auth.setRegistrationOpen(false));
            case "start" -> run(sender, () -> auth.setRegistrationOpen(true));
            case "list" -> {
                var users = auth.store().all();
                msg(sender, "등록 " + users.size() + "명 (등록 "
                        + (auth.store().registrationOpen() ? "가능" : "정지") + " 상태)", NamedTextColor.YELLOW);
                if (!users.isEmpty()) {
                    msg(sender, String.join(", ", users.stream().map(AuthUser::userName).toList()), NamedTextColor.GRAY);
                }
                var blocked = auth.store().blockedNames();
                if (!blocked.isEmpty()) msg(sender, "차단: " + String.join(", ", blocked), NamedTextColor.RED);
            }
            case "info" -> {
                AuthUser user = name == null ? null : auth.store().byName(name);
                if (user == null) {
                    msg(sender, auth.settings().message("not-found"), NamedTextColor.RED);
                    return;
                }
                msg(sender, "userName: " + user.userName(), NamedTextColor.YELLOW);
                msg(sender, "마인크래프트: " + user.minecraftName() + " (" + user.uuid() + ")", NamedTextColor.GRAY);
                msg(sender, "디스코드: " + (user.discordId().isEmpty() ? "(없음)"
                        : user.discordName() + " (" + user.discordId() + ")"), NamedTextColor.GRAY);
                msg(sender, "등록: " + user.registeredAt() + " / " + user.registeredBy(), NamedTextColor.GRAY);
            }
            default -> msg(sender, "사용법: /" + label + " <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY);
        }
    }

    public List<String> complete(CommandSender sender, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("darkforest.admin") || args.length == 0) return out;
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> options = List.of();
        if (args.length == 1) {
            options = SUBS;
        } else if (args.length == 2) {
            options = switch (normalize(args[0])) {
                case "delete", "block", "info" -> auth.store().all().stream().map(AuthUser::userName).toList();
                case "unblock" -> auth.store().blockedNames();
                default -> List.of();
            };
        }
        for (String o : options) if (o.toLowerCase(Locale.ROOT).startsWith(typed)) out.add(o);
        return out;
    }

    /** 한글 하위 명령어도 허용 */
    private static String normalize(String sub) {
        return switch (sub.toLowerCase(Locale.ROOT)) {
            case "등록" -> "register";
            case "등록삭제", "삭제" -> "delete";
            case "등록차단", "차단" -> "block";
            case "차단해제" -> "unblock";
            case "등록정지", "정지" -> "stop";
            case "등록시작", "시작" -> "start";
            case "목록" -> "list";
            case "정보" -> "info";
            default -> sub.toLowerCase(Locale.ROOT);
        };
    }

    private void run(CommandSender sender, Supplier<AuthService.Result> work) {
        Scheduler.runAsync(plugin, () -> {
            var result = work.get();
            Scheduler.runFor(plugin, sender, () ->
                    msg(sender, result.message(), result.ok() ? NamedTextColor.GREEN : NamedTextColor.RED));
        });
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        TextUtil.send(sender, Component.text(text, color));
    }
}
