package io.github.lumpq.darkforest.core.family;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.auth.AuthUser;
import io.github.lumpq.darkforest.core.scheduler.Scheduler;
import io.github.lumpq.darkforest.core.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Game/console commands for the auth-linked family system. */
public final class FamilyCommand {
    private static final List<String> SUBS = List.of("create", "remove", "member", "leader", "kick", "list", "info", "settings");

    private final DarkforestImpl darkforest;
    private final JavaPlugin plugin;
    private final FamilyService families;

    public FamilyCommand(DarkforestImpl darkforest, FamilyService families) {
        this.darkforest = darkforest;
        this.plugin = darkforest.plugin();
        this.families = families;
    }

    public void handle(CommandSender sender, String label, String[] args) {
        if (!hasAdminAccess(sender)) {
            msg(sender, "권한이 없습니다.", NamedTextColor.RED);
            return;
        }
        if (args.length == 0) {
            usage(sender, label);
            return;
        }
        String sub = normalize(args[0]);
        if (sub.equals("list")) {
            run(sender, families::listFamilies);
            return;
        }
        if (sub.equals("info")) {
            if (args.length != 2) {
                msg(sender, "사용법: /" + label + " info <familyName>", NamedTextColor.GRAY);
                return;
            }
            run(sender, () -> families.info(args[1]));
            return;
        }
        switch (sub) {
            case "create" -> {
                if (args.length != 2 && args.length != 3) {
                    msg(sender, "사용법: /" + label + " create <familyName> [leaderName]", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> families.create(args[1], args.length == 3 ? args[2] : null));
            }
            case "remove" -> {
                if (args.length != 2) {
                    msg(sender, "사용법: /" + label + " remove <familyName>", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> families.remove(args[1]));
            }
            case "member" -> {
                if (args.length != 3) {
                    msg(sender, "사용법: /" + label + " member <familyName> <memberName>", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> families.addMember(args[1], args[2]));
            }
            case "leader" -> {
                if (args.length != 3) {
                    msg(sender, "사용법: /" + label + " leader <familyName> <leaderName>", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> families.setLeader(args[1], args[2]));
            }
            case "kick" -> {
                if (args.length != 3) {
                    msg(sender, "사용법: /" + label + " kick <familyName> <memberName>", NamedTextColor.GRAY);
                    return;
                }
                run(sender, () -> families.removeMember(args[1], args[2]));
            }
            case "settings" -> settings(sender, label, args);
            default -> usage(sender, label);
        }
    }

    private void settings(CommandSender sender, String label, String[] args) {
        if (args.length < 4) {
            msg(sender, "사용법: /" + label + " settings <prefix|description|max-members> <familyName> <value>", NamedTextColor.GRAY);
            return;
        }
        String setting = normalize(args[1]);
        String familyName = args[2];
        switch (setting) {
            case "prefix" -> run(sender, () -> families.setPrefix(familyName, String.join(" ", Arrays.copyOfRange(args, 3, args.length))));
            case "description" -> run(sender, () -> families.setDescription(familyName, String.join(" ", Arrays.copyOfRange(args, 3, args.length))));
            case "max-members" -> {
                if (args.length != 4) {
                    msg(sender, "사용법: /" + label + " settings max-members <familyName> <count>", NamedTextColor.GRAY);
                    return;
                }
                try {
                    int count = Integer.parseInt(args[3]);
                    run(sender, () -> families.setMaxMembers(familyName, count));
                } catch (NumberFormatException e) {
                    msg(sender, "인원은 0 이상의 정수로 입력하세요.", NamedTextColor.RED);
                }
            }
            default -> msg(sender, "가문 설정: prefix, description, max-members", NamedTextColor.GRAY);
        }
    }

    public List<String> complete(CommandSender sender, String[] args) {
        List<String> out = new ArrayList<>();
        if (!hasAdminAccess(sender) || args.length == 0) return out;
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> options = List.of();
        if (args.length == 1) {
            options = SUBS;
        } else if (args.length == 2 && normalize(args[0]).equals("settings")) {
            options = List.of("prefix", "description", "max-members");
        } else if ((args.length == 2 && List.of("remove", "info").contains(normalize(args[0])))
                || (args.length == 2 && List.of("member", "leader", "kick").contains(normalize(args[0])))
                || (args.length == 3 && normalize(args[0]).equals("settings"))) {
            options = families.store().all().stream().map(FamilyData::familyName).toList();
        } else if ((args.length == 3 && List.of("create", "member", "leader", "kick").contains(normalize(args[0])))) {
            options = darkforest.auth().store().all().stream().map(AuthUser::userName).toList();
        }
        for (String option : options) if (option.toLowerCase(Locale.ROOT).startsWith(typed)) out.add(option);
        return out;
    }

    private static String normalize(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "생성" -> "create";
            case "삭제" -> "remove";
            case "멤버", "추가" -> "member";
            case "리더" -> "leader";
            case "추방" -> "kick";
            case "목록" -> "list";
            case "정보" -> "info";
            case "설정" -> "settings";
            case "접두사", "선행사" -> "prefix";
            case "소개" -> "description";
            case "최대인원", "최대멤버" -> "max-members";
            default -> value.toLowerCase(Locale.ROOT);
        };
    }

    private static boolean hasAdminAccess(CommandSender sender) {
        return sender.isOp() || sender.hasPermission("darkforest.admin");
    }

    private static void usage(CommandSender sender, String label) {
        msg(sender, "사용법: /" + label + " <" + String.join("|", SUBS) + ">", NamedTextColor.GRAY);
    }

    private void run(CommandSender sender, Supplier<FamilyService.Result> work) {
        Scheduler.runAsync(plugin, () -> {
            FamilyService.Result result = work.get();
            Scheduler.runFor(plugin, sender, () -> msg(sender, result.message(), result.ok() ? NamedTextColor.GREEN : NamedTextColor.RED));
        });
    }

    private static void msg(CommandSender sender, String text, NamedTextColor color) {
        TextUtil.send(sender, Component.text(text, color));
    }
}
