package io.github.lumpq.darkforest.core.auth;

import io.github.lumpq.darkforest.core.DarkforestImpl;
import io.github.lumpq.darkforest.core.family.FamilyService;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Routes Discord family slash and message commands to the family service. */
public final class DiscordCommandRouter {
    private final DarkforestImpl darkforest;
    private final AuthSettings settings;
    private final Consumer<Runnable> async;
    private final Predicate<Member> isAdmin;

    public DiscordCommandRouter(DarkforestImpl darkforest, AuthSettings settings, Consumer<Runnable> async, Predicate<Member> isAdmin) {
        this.darkforest = darkforest;
        this.settings = settings;
        this.async = async;
        this.isAdmin = isAdmin;
    }

    public void handleFamilySlash(SlashCommandInteractionEvent event) {
        Member member = event.getMember();
        String subcommand = event.getSubcommandName();
        if (member == null || subcommand == null) return;
        if (!isAdmin.test(member)) {
            event.reply(settings.message("no-permission")).setEphemeral(true).queue();
            return;
        }
        event.deferReply(true).queue(hook -> async.accept(() -> {
            FamilyService.Result result = executeFamily(subcommand, option(event, "familyname"),
                    option(event, "leadername"), option(event, "membername"),
                    option(event, "prefix"), option(event, "description"), integerOption(event),
                    option(event, "setting"), option(event, "value"));
            hook.sendMessage(result.message()).setEphemeral(true).queue();
        }));
    }

    public void handleFamilyMessage(MessageReceivedEvent event, String[] parts) {
        var message = event.getMessage();
        Member member = event.getMember();
        if (member == null) return;
        if (!isAdmin.test(member)) {
            message.reply(settings.message("no-permission")).mentionRepliedUser(false).queue();
            return;
        }
        String action = parts.length > 1 ? familyAction(parts[1]) : "";
        String[] args = Arrays.copyOfRange(parts, Math.min(parts.length, 2), parts.length);
        if (action.equals("settings")) {
            if (args.length == 0) {
                action = "";
            } else {
                action = familyAction(args[0]);
                args = Arrays.copyOfRange(args, 1, args.length);
            }
        }
        String finalAction = action;
        String[] finalArgs = args;
        async.accept(() -> {
            FamilyService.Result result;
            try {
                result = executeFamilyMessage(finalAction, finalArgs);
            } catch (IllegalArgumentException exception) {
                result = new FamilyService.Result(false, "가문 명령 사용법: 가문 생성 <leaderName> | 가문 삭제 <familyName> | 가문 멤버 <familyName> <memberName> | 가문 리더 <familyName> <leaderName> | 가문 추방 <familyName> <memberName> | 가문 목록 | 가문 정보 <familyName> | 가문 설정 <접두사|소개|최대인원> ...");
            }
            message.reply(result.message()).mentionRepliedUser(false).queue();
        });
    }

    public SlashCommandData familyCommand() {
        return Commands.slash("family", "가문 관리 명령어")
                .addSubcommands(
                        new SubcommandData("create", "가문을 만들고 선택적으로 리더를 지정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "leadername", "인증 userName 리더 (선택)", false),
                        new SubcommandData("create-empty", "리더와 멤버가 없는 가문을 만듭니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("create-for-leader", "leaderName을 이름으로 가문을 만들고 리더로 지정합니다")
                                .addOption(OptionType.STRING, "leadername", "인증 userName", true),
                        new SubcommandData("remove", "가문을 삭제합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("member", "인증된 사용자를 멤버로 추가합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "membername", "인증 userName", true),
                        new SubcommandData("leader", "리더가 없는 가문에 리더를 지정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "leadername", "인증 userName", true),
                        new SubcommandData("kick", "멤버를 가문에서 추방합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "membername", "인증 userName", true),
                        new SubcommandData("list", "가문 목록을 표시합니다"),
                        new SubcommandData("info", "가문 정보를 표시합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true),
                        new SubcommandData("prefix", "MiniMessage 접두사를 설정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "prefix", "MiniMessage 접두사", true),
                        new SubcommandData("description", "가문 소개를 설정합니다")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "description", "가문 소개", true),
                        new SubcommandData("max-members", "가문 최대 인원을 설정합니다 (0은 무제한)")
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.INTEGER, "count", "최대 인원", true),
                        new SubcommandData("settings", "가문 설정을 변경합니다")
                                .addOption(OptionType.STRING, "setting", "prefix, description, max-members 중 설정", true)
                                .addOption(OptionType.STRING, "familyname", "가문 이름", true)
                                .addOption(OptionType.STRING, "value", "설정 값", true));
    }

    private FamilyService.Result executeFamilyMessage(String action, String[] args) {
        FamilyService families = darkforest.familyService();
        if (families == null) return new FamilyService.Result(false, "가문 서비스를 사용할 수 없습니다.");
        return switch (action) {
            case "create" -> {
                if (args.length == 1) yield families.create(args[0], args[0]);
                if (args.length == 2) yield families.create(args[0], args[1]);
                throw new IllegalArgumentException();
            }
            case "create-empty" -> args.length == 1 ? families.create(args[0], null) : throwUsage();
            case "remove" -> args.length == 1 ? families.remove(args[0]) : throwUsage();
            case "member" -> args.length == 2 ? families.addMember(args[0], args[1]) : throwUsage();
            case "leader" -> args.length == 2 ? families.setLeader(args[0], args[1]) : throwUsage();
            case "kick" -> args.length == 2 ? families.removeMember(args[0], args[1]) : throwUsage();
            case "list" -> families.listFamilies();
            case "info" -> args.length == 1 ? families.info(args[0]) : throwUsage();
            case "prefix" -> args.length >= 2 ? families.setPrefix(args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length))) : throwUsage();
            case "description" -> args.length >= 2 ? families.setDescription(args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length))) : throwUsage();
            case "max-members" -> args.length == 2 ? families.setMaxMembers(args[0], Integer.parseInt(args[1])) : throwUsage();
            default -> throwUsage();
        };
    }

    private FamilyService.Result executeFamily(String action, String familyName, String leaderName,
                                               String memberName, String prefix, String description, long count,
                                               String setting, String value) {
        FamilyService families = darkforest.familyService();
        if (families == null) return new FamilyService.Result(false, "가문 서비스를 사용할 수 없습니다.");
        return switch (action) {
            case "create" -> families.create(familyName, leaderName);
            case "create-empty" -> families.create(familyName, null);
            case "create-for-leader" -> families.create(leaderName, leaderName);
            case "remove" -> families.remove(familyName);
            case "member" -> families.addMember(familyName, memberName);
            case "leader" -> families.setLeader(familyName, leaderName);
            case "kick" -> families.removeMember(familyName, memberName);
            case "list" -> families.listFamilies();
            case "info" -> families.info(familyName);
            case "prefix" -> families.setPrefix(familyName, prefix);
            case "description" -> families.setDescription(familyName, description);
            case "max-members" -> count < Integer.MIN_VALUE || count > Integer.MAX_VALUE
                    ? new FamilyService.Result(false, "최대 인원은 0 이상의 정수로 입력하세요.")
                    : families.setMaxMembers(familyName, (int) count);
            case "settings" -> executeFamilySetting(families, familyName, setting, value);
            default -> new FamilyService.Result(false, "알 수 없는 가문 명령입니다.");
        };
    }

    private static FamilyService.Result executeFamilySetting(FamilyService families, String familyName,
                                                               String setting, String value) {
        if (setting == null || value == null) return new FamilyService.Result(false, "설정, 가문 이름, 값을 모두 입력하세요.");
        return switch (setting.toLowerCase(Locale.ROOT)) {
            case "prefix" -> families.setPrefix(familyName, value);
            case "description" -> families.setDescription(familyName, value);
            case "max-members" -> {
                try {
                    yield families.setMaxMembers(familyName, Integer.parseInt(value));
                } catch (NumberFormatException exception) {
                    yield new FamilyService.Result(false, "최대 인원은 0 이상의 정수로 입력하세요.");
                }
            }
            default -> new FamilyService.Result(false, "설정은 prefix, description, max-members 중 하나여야 합니다.");
        };
    }

    private static FamilyService.Result throwUsage() {
        throw new IllegalArgumentException("invalid family command");
    }

    private static String option(SlashCommandInteractionEvent event, String name) {
        OptionMapping option = event.getOption(name);
        return option == null ? null : option.getAsString().trim();
    }

    private static long integerOption(SlashCommandInteractionEvent event) {
        OptionMapping option = event.getOption("count");
        return option == null ? 0 : option.getAsLong();
    }

    private static String familyAction(String action) {
        return switch (action.toLowerCase(Locale.ROOT)) {
            case "create", "생성" -> "create";
            case "create-empty", "빈가문" -> "create-empty";
            case "remove", "delete", "삭제" -> "remove";
            case "member", "멤버", "추가" -> "member";
            case "leader", "리더" -> "leader";
            case "kick", "추방" -> "kick";
            case "list", "목록" -> "list";
            case "info", "정보" -> "info";
            case "prefix", "접두사", "선행사" -> "prefix";
            case "description", "소개" -> "description";
            case "max-members", "최대인원", "최대멤버" -> "max-members";
            case "settings", "설정" -> "settings";
            default -> "";
        };
    }
}
